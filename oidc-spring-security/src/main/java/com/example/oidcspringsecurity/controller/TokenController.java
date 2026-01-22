package com.example.oidcspringsecurity.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Spring Security OAuth2 Client를 사용한 토큰 확인
 * 프레임워크가 OIDC 흐름을 자동으로 처리
 */
@RestController
public class TokenController {

    @GetMapping("/")
    public Map<String, Object> home() {
        return Map.of(
            "message", "Keycloak OIDC - Spring Security OAuth2 Client",
            "description", "Spring Security가 OIDC 흐름을 자동으로 처리",
            "endpoints", Map.of(
                "1. 로그인 시작", "/oauth2/authorization/keycloak",
                "2. 콜백 (Spring이 자동 처리)", "/login/oauth2/code/keycloak",
                "3. 토큰 정보 확인", "/token-info",
                "4. 사용자 정보", "/userinfo"
            ),
            "note", "Spring Security가 Authorization, Token 교환을 자동으로 처리합니다."
        );
    }

    /**
     * 토큰 정보 확인
     * Spring Security가 자동으로 토큰을 관리
     */
    @GetMapping("/token-info")
    public Map<String, Object> tokenInfo(
            @AuthenticationPrincipal OidcUser oidcUser,
            @RegisteredOAuth2AuthorizedClient("keycloak") OAuth2AuthorizedClient authorizedClient) {

        Map<String, Object> result = new LinkedHashMap<>();

        // 사용자 정보 (ID Token에서 추출)
        result.put("subject", oidcUser.getSubject());
        result.put("name", oidcUser.getFullName());
        result.put("email", oidcUser.getEmail());
        result.put("claims", oidcUser.getClaims());

        // Access Token
        result.put("access_token", authorizedClient.getAccessToken().getTokenValue());

        // Refresh Token
        if (authorizedClient.getRefreshToken() != null) {
            result.put("refresh_token", authorizedClient.getRefreshToken().getTokenValue());
        }

        // ID Token
        result.put("id_token", oidcUser.getIdToken().getTokenValue());

        return result;
    }

    /**
     * 사용자 정보 (간략)
     */
    @GetMapping("/userinfo")
    public Map<String, Object> userInfo(@AuthenticationPrincipal OidcUser oidcUser) {
        return Map.of(
            "sub", oidcUser.getSubject(),
            "name", oidcUser.getFullName() != null ? oidcUser.getFullName() : "N/A",
            "email", oidcUser.getEmail() != null ? oidcUser.getEmail() : "N/A",
            "preferred_username", oidcUser.getPreferredUsername() != null ? oidcUser.getPreferredUsername() : "N/A"
        );
    }
}
