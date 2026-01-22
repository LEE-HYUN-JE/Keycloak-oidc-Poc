# Keycloak OIDC PoC

Keycloak을 사용한 OIDC(OpenID Connect) Authorization Code Flow 구현 예제입니다.

두 가지 방식으로 구현되어 있어, 프로젝트 상황에 맞게 참고할 수 있습니다.

---

## 모듈 구조

```
keycloak-oidc-poc/
├── oidc-direct/           # 직접 구현 (프레임워크 무관)
├── oidc-spring-security/  # Spring Security OAuth2 Client 사용
├── .env                   # 환경변수 (공통)
└── README.md
```

| 모듈 | 포트 | 설명 |
|------|------|------|
| `oidc-direct` | 8081 | OIDC 엔드포인트를 직접 호출. Python, Node.js 등 다른 언어 참고용 |
| `oidc-spring-security` | 8082 | Spring Security OAuth2 Client 사용. Spring 프로젝트에서 권장 |

---

## 사전 조건

### 1. Keycloak 실행

```bash
# keycloak-playground 디렉토리에서
docker-compose up -d
```

Keycloak Admin: `http://localhost:8080/admin` (admin/admin)

### 2. Keycloak 설정

#### Realm 생성
- Realm name: `Ajou`

#### Client 생성
- Client ID: `oidc-demo`
- Client authentication: **ON**
- Standard flow: **ON**

#### Valid redirect URIs 등록
```
http://localhost:8081/callback
http://localhost:8082/login/oauth2/code/keycloak
```

#### Web origins 등록
```
http://localhost:8081
http://localhost:8082
```

#### Client Secret 복사
- Credentials 탭에서 복사

#### 테스트 사용자 생성
- Users → Add user → Credentials 탭에서 비밀번호 설정

### 3. 환경변수 설정

`.env` 파일 수정:
```
KEYCLOAK_CLIENT_ID=oidc-demo
KEYCLOAK_CLIENT_SECRET=<복사한 시크릿>
KEYCLOAK_ISSUER_URI=http://localhost:8080/realms/Ajou
```

---

## 실행

### oidc-direct (포트 8081)

```bash
./gradlew :oidc-direct:bootRun
```

테스트:
1. `http://localhost:8081/` - 엔드포인트 목록
2. `http://localhost:8081/login` - 로그인 시작
3. Keycloak 로그인
4. `http://localhost:8081/token-info` - 토큰 확인

### oidc-spring-security (포트 8082)

```bash
./gradlew :oidc-spring-security:bootRun
```

테스트:
1. `http://localhost:8082/` - 엔드포인트 목록
2. `http://localhost:8082/oauth2/authorization/keycloak` - 로그인 시작
3. Keycloak 로그인
4. `http://localhost:8082/token-info` - 토큰 확인

---

## OIDC Authorization Code Flow

```
┌──────────┐     ┌──────────┐     ┌──────────┐
│  Browser │     │ Backend  │     │ Keycloak │
└────┬─────┘     └────┬─────┘     └────┬─────┘
     │                │                │
     │ 1. /login      │                │
     │───────────────>│                │
     │                │                │
     │ 2. 302 Redirect to Keycloak    │
     │<───────────────│                │
     │                │                │
     │ 3. GET /auth?client_id=...     │
     │────────────────────────────────>│
     │                │                │
     │ 4. 로그인 페이지 표시            │
     │<────────────────────────────────│
     │                │                │
     │ 5. 사용자 로그인                 │
     │────────────────────────────────>│
     │                │                │
     │ 6. 302 ?code=xxx               │
     │<────────────────────────────────│
     │                │                │
     │ 7. GET /callback?code=xxx      │
     │───────────────>│                │
     │                │                │
     │                │ 8. POST /token │
     │                │───────────────>│
     │                │                │
     │                │ 9. 토큰 응답    │
     │                │<───────────────│
     │                │                │
     │ 10. 세션 생성 + 리다이렉트       │
     │<───────────────│                │
```

---

## Keycloak OIDC 엔드포인트

| 엔드포인트 | URL | 용도 |
|-----------|-----|------|
| Discovery | `{issuer}/.well-known/openid-configuration` | 전체 엔드포인트 목록 |
| Authorization | `{issuer}/protocol/openid-connect/auth` | 로그인 페이지 (GET) |
| Token | `{issuer}/protocol/openid-connect/token` | 토큰 교환 (POST) |
| UserInfo | `{issuer}/protocol/openid-connect/userinfo` | 사용자 정보 (GET) |
| Logout | `{issuer}/protocol/openid-connect/logout` | 로그아웃 |

> `{issuer}` = `http://localhost:8080/realms/Ajou`

---

## 두 방식 비교

| 항목 | oidc-direct | oidc-spring-security |
|------|-------------|---------------------|
| 의존성 | Spring Web만 | Spring Security OAuth2 Client |
| 구현 복잡도 | 직접 HTTP 요청 | 설정만으로 완료 |
| 콜백 URL | `/callback` | `/login/oauth2/code/keycloak` |
| 장점 | 언어 무관 참고 가능 | 코드 간결, 보안 기능 포함 |
| 단점 | 보일러플레이트 많음 | Spring 의존 |

---

## 참고 문서

- [Keycloak Documentation](https://www.keycloak.org/documentation)
- [OpenID Connect Specification](https://openid.net/specs/openid-connect-core-1_0.html)
- [Spring Security OAuth2 Client](https://docs.spring.io/spring-security/reference/servlet/oauth2/client/index.html)
