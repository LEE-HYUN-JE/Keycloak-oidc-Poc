package com.example.oidcdirect.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * OIDC Authorization Code Flow 직접 구현
 * Spring Security 없이 Keycloak 엔드포인트를 직접 호출
 */
@RestController
public class OidcController {

    @Value("${keycloak.issuer-uri}")
    private String issuerUri;

    @Value("${keycloak.client-id}")
    private String clientId;

    @Value("${keycloak.client-secret}")
    private String clientSecret;

    @Value("${keycloak.redirect-uri}")
    private String redirectUri;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 홈 - OIDC 엔드포인트 설명
     */
    @GetMapping("/")
    public Map<String, Object> home() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("message", "Keycloak OIDC - Direct Implementation (No Spring Security)");
        result.put("description", "프레임워크 의존 없이 OIDC 엔드포인트를 직접 호출하는 방식");

        Map<String, String> endpoints = new LinkedHashMap<>();
        endpoints.put("1. 로그인 시작", "/login");
        endpoints.put("2. 콜백 (Keycloak이 호출)", "/callback");
        endpoints.put("3. 토큰 정보 확인", "/token-info");
        endpoints.put("4. 사용자 정보", "/userinfo");
        endpoints.put("5. 토큰 검증", "/introspect");
        endpoints.put("6. 토큰 갱신", "/refresh");
        endpoints.put("7. 로그아웃", "/logout");
        result.put("endpoints", endpoints);

        Map<String, String> keycloakEndpoints = new LinkedHashMap<>();
        keycloakEndpoints.put("Authorization", issuerUri + "/protocol/openid-connect/auth");
        keycloakEndpoints.put("Token", issuerUri + "/protocol/openid-connect/token");
        keycloakEndpoints.put("UserInfo", issuerUri + "/protocol/openid-connect/userinfo");
        keycloakEndpoints.put("Introspect", issuerUri + "/protocol/openid-connect/token/introspect");
        keycloakEndpoints.put("Logout", issuerUri + "/protocol/openid-connect/logout");
        keycloakEndpoints.put("Discovery", issuerUri + "/.well-known/openid-configuration");
        result.put("keycloak_endpoints", keycloakEndpoints);

        return result;
    }

    /**
     * STEP 1: 로그인 시작 - Keycloak Authorization Endpoint로 리다이렉트
     *
     * GET {issuer}/protocol/openid-connect/auth
     *   ?client_id={clientId}
     *   &redirect_uri={redirectUri}
     *   &response_type=code
     *   &scope=openid profile email
     *   &state={csrf_token}
     */
    @GetMapping("/login")
    public ResponseEntity<Void> login(HttpSession session) {
        // CSRF 방지용 state 생성
        String state = UUID.randomUUID().toString();
        session.setAttribute("oauth_state", state);

        // Authorization URL 생성
        String authorizationUrl = issuerUri + "/protocol/openid-connect/auth"
            + "?client_id=" + encode(clientId)
            + "&redirect_uri=" + encode(redirectUri)
            + "&response_type=code"
            + "&scope=" + encode("openid profile email")
            + "&state=" + encode(state);

        return ResponseEntity.status(HttpStatus.FOUND)
            .header(HttpHeaders.LOCATION, authorizationUrl)
            .build();
    }

    /**
     * STEP 2: 콜백 - Keycloak에서 code를 받아서 Token Endpoint로 교환
     *
     * Keycloak이 리다이렉트: GET /callback?code=xxx&state=xxx
     *
     * 백엔드가 Token Endpoint 호출:
     * POST {issuer}/protocol/openid-connect/token
     *   grant_type=authorization_code
     *   &client_id={clientId}
     *   &client_secret={clientSecret}
     *   &redirect_uri={redirectUri}
     *   &code={code}
     */
    @GetMapping("/callback")
    public ResponseEntity<?> callback(
            @RequestParam("code") String code,
            @RequestParam("state") String state,
            HttpSession session) {

        // State 검증 (CSRF 방지)
        String savedState = (String) session.getAttribute("oauth_state");
        if (savedState == null || !savedState.equals(state)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid state"));
        }

        // Token Endpoint 호출
        String tokenEndpoint = issuerUri + "/protocol/openid-connect/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "authorization_code");
        body.add("client_id", clientId);
        body.add("client_secret", clientSecret);
        body.add("redirect_uri", redirectUri);
        body.add("code", code);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(tokenEndpoint, request, String.class);
            JsonNode tokenResponse = objectMapper.readTree(response.getBody());

            // 세션에 토큰 저장
            session.setAttribute("access_token", tokenResponse.get("access_token").asText());
            session.setAttribute("id_token", tokenResponse.get("id_token").asText());
            if (tokenResponse.has("refresh_token")) {
                session.setAttribute("refresh_token", tokenResponse.get("refresh_token").asText());
            }

            return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, "/token-info")
                .build();

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Token exchange failed", "message", e.getMessage()));
        }
    }

    /**
     * STEP 3: 토큰 정보 확인
     */
    @GetMapping("/token-info")
    public ResponseEntity<?> tokenInfo(HttpSession session) {
        String accessToken = (String) session.getAttribute("access_token");
        String idToken = (String) session.getAttribute("id_token");

        if (accessToken == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Not logged in", "login_url", "/login"));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("access_token", accessToken);
        result.put("id_token", idToken);
        result.put("refresh_token", session.getAttribute("refresh_token"));

        // ID Token 디코딩 (JWT payload)
        try {
            String[] parts = idToken.split("\\.");
            String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
            result.put("id_token_claims", objectMapper.readTree(payload));
        } catch (Exception e) {
            result.put("id_token_decode_error", e.getMessage());
        }

        return ResponseEntity.ok(result);
    }

    /**
     * UserInfo Endpoint 호출
     *
     * GET {issuer}/protocol/openid-connect/userinfo
     * Authorization: Bearer {access_token}
     */
    @GetMapping("/userinfo")
    public ResponseEntity<?> userinfo(HttpSession session) {
        String accessToken = (String) session.getAttribute("access_token");

        if (accessToken == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Not logged in"));
        }

        String userinfoEndpoint = issuerUri + "/protocol/openid-connect/userinfo";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);

        HttpEntity<Void> request = new HttpEntity<>(headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                userinfoEndpoint, HttpMethod.GET, request, String.class);
            return ResponseEntity.ok(objectMapper.readTree(response.getBody()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "UserInfo request failed", "message", e.getMessage()));
        }
    }

    /**
     * Token Introspection - 토큰 유효성 검증
     *
     * POST {issuer}/protocol/openid-connect/token/introspect
     * Authorization: Basic {base64(client_id:client_secret)}
     * Body: token={access_token}
     *
     * Resource Server에서 토큰 검증 시 사용
     */
    @GetMapping("/introspect")
    public ResponseEntity<?> introspect(HttpSession session) {
        String accessToken = (String) session.getAttribute("access_token");

        if (accessToken == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "Not logged in", "login_url", "/login"));
        }

        return introspectToken(accessToken, "access_token");
    }

    /**
     * 특정 토큰을 직접 검증 (외부에서 토큰을 받아서 검증할 때 사용)
     *
     * POST /introspect
     * Body: { "token": "eyJ..." }
     */
    @PostMapping("/introspect")
    public ResponseEntity<?> introspectToken(@RequestBody Map<String, String> body) {
        String token = body.get("token");
        String tokenTypeHint = body.getOrDefault("token_type_hint", "access_token");

        if (token == null || token.isEmpty()) {
            return ResponseEntity.badRequest()
                .body(Map.of("error", "token is required"));
        }

        return introspectToken(token, tokenTypeHint);
    }

    /**
     * Keycloak Token Introspection 호출
     */
    private ResponseEntity<?> introspectToken(String token, String tokenTypeHint) {
        String introspectEndpoint = issuerUri + "/protocol/openid-connect/token/introspect";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        // Basic Auth: base64(client_id:client_secret)
        headers.setBasicAuth(clientId, clientSecret);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("token", token);
        body.add("token_type_hint", tokenTypeHint);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(introspectEndpoint, request, String.class);
            JsonNode introspectResponse = objectMapper.readTree(response.getBody());

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("active", introspectResponse.get("active").asBoolean());

            if (introspectResponse.get("active").asBoolean()) {
                result.put("token_info", introspectResponse);
                result.put("description", "토큰이 유효합니다");
            } else {
                result.put("description", "토큰이 만료되었거나 유효하지 않습니다");
            }

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Token introspection failed", "message", e.getMessage()));
        }
    }

    /**
     * Token Refresh - Access Token 갱신
     *
     * POST {issuer}/protocol/openid-connect/token
     * Body: grant_type=refresh_token&refresh_token={refresh_token}&client_id=...&client_secret=...
     */
    @GetMapping("/refresh")
    public ResponseEntity<?> refreshToken(HttpSession session) {
        String refreshToken = (String) session.getAttribute("refresh_token");

        if (refreshToken == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("error", "No refresh token available", "login_url", "/login"));
        }

        String tokenEndpoint = issuerUri + "/protocol/openid-connect/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "refresh_token");
        body.add("client_id", clientId);
        body.add("client_secret", clientSecret);
        body.add("refresh_token", refreshToken);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<String> response = restTemplate.postForEntity(tokenEndpoint, request, String.class);
            JsonNode tokenResponse = objectMapper.readTree(response.getBody());

            // 새 토큰으로 세션 업데이트
            String newAccessToken = tokenResponse.get("access_token").asText();
            String newIdToken = tokenResponse.get("id_token").asText();
            session.setAttribute("access_token", newAccessToken);
            session.setAttribute("id_token", newIdToken);

            if (tokenResponse.has("refresh_token")) {
                session.setAttribute("refresh_token", tokenResponse.get("refresh_token").asText());
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("message", "Token refreshed successfully");
            result.put("access_token", newAccessToken);
            result.put("id_token", newIdToken);
            result.put("expires_in", tokenResponse.get("expires_in").asInt());

            if (tokenResponse.has("refresh_token")) {
                result.put("refresh_token", tokenResponse.get("refresh_token").asText());
                result.put("refresh_expires_in", tokenResponse.get("refresh_expires_in").asInt());
            }

            return ResponseEntity.ok(result);

        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", "Token refresh failed", "message", e.getMessage()));
        }
    }

    /**
     * 로그아웃
     */
    @GetMapping("/logout")
    public ResponseEntity<?> logout(HttpSession session) {
        String idToken = (String) session.getAttribute("id_token");
        session.invalidate();

        if (idToken != null) {
            String logoutUrl = issuerUri + "/protocol/openid-connect/logout"
                + "?id_token_hint=" + encode(idToken)
                + "&post_logout_redirect_uri=" + encode("http://localhost:8081/");

            return ResponseEntity.ok(Map.of(
                "message", "Logged out from application",
                "keycloak_logout_url", logoutUrl
            ));
        }

        return ResponseEntity.ok(Map.of("message", "Logged out"));
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
