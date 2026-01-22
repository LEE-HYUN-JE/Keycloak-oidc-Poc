# oidc-spring-security

**Spring Security OAuth2 Client**를 사용한 OIDC 구현 모듈입니다.

Spring 프로젝트에서 Keycloak SSO를 연동할 때 권장하는 방식입니다.

---

## 포트

- **8082**

---

## 엔드포인트

| URL | 설명 |
|-----|------|
| `/` | 엔드포인트 목록 |
| `/oauth2/authorization/keycloak` | 로그인 시작 (Spring이 자동 생성) |
| `/login/oauth2/code/keycloak` | 콜백 (Spring이 자동 처리) |
| `/token-info` | 토큰 정보 확인 |
| `/userinfo` | 사용자 정보 조회 |

---

## 실행

```bash
# 프로젝트 루트에서
./gradlew :oidc-spring-security:bootRun
```

---

## 설정

### application.yml

```yaml
spring:
  security:
    oauth2:
      client:
        registration:
          keycloak:
            client-id: ${KEYCLOAK_CLIENT_ID}
            client-secret: ${KEYCLOAK_CLIENT_SECRET}
            scope: openid, profile, email
            authorization-grant-type: authorization_code
            redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"
        provider:
          keycloak:
            issuer-uri: ${KEYCLOAK_ISSUER_URI}
```

### SecurityConfig

```java
@Bean
public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/", "/error").permitAll()
            .anyRequest().authenticated()
        )
        .oauth2Login(oauth2 -> oauth2
            .defaultSuccessUrl("/token-info", true)
        );
    return http.build();
}
```

---

## Spring Security가 자동으로 처리하는 것

1. **Authorization Request 생성**
   - `/oauth2/authorization/keycloak` 접근 시 자동으로 Keycloak 로그인 페이지로 리다이렉트

2. **콜백 처리**
   - `/login/oauth2/code/keycloak`에서 code 수신 및 token 교환 자동 처리

3. **토큰 관리**
   - Access Token, Refresh Token, ID Token을 `OAuth2AuthorizedClient`로 관리

4. **보안 기능**
   - CSRF 방지 (state 파라미터)
   - 토큰 갱신 자동 처리

---

## 토큰 접근 방법

### Controller에서

```java
@GetMapping("/token-info")
public Map<String, Object> tokenInfo(
        @AuthenticationPrincipal OidcUser oidcUser,
        @RegisteredOAuth2AuthorizedClient("keycloak") OAuth2AuthorizedClient client) {

    // ID Token Claims
    oidcUser.getClaims();

    // Access Token
    client.getAccessToken().getTokenValue();

    // Refresh Token
    client.getRefreshToken().getTokenValue();
}
```

### Service에서

```java
@Autowired
private OAuth2AuthorizedClientService clientService;

public void someMethod(Authentication authentication) {
    OAuth2AuthorizedClient client = clientService.loadAuthorizedClient(
        "keycloak",
        authentication.getName()
    );
    String accessToken = client.getAccessToken().getTokenValue();
}
```

---

## oidc-direct와의 차이

| 항목 | oidc-direct | oidc-spring-security |
|------|-------------|---------------------|
| Authorization 요청 | 직접 URL 생성 | Spring이 자동 생성 |
| Token 교환 | RestTemplate으로 직접 | Spring이 자동 처리 |
| 토큰 저장 | HttpSession에 직접 | OAuth2AuthorizedClient |
| CSRF 방지 | state 직접 생성/검증 | Spring이 자동 처리 |
| 코드량 | 100줄+ | 설정 20줄 |
