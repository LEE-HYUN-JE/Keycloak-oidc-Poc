# Keycloak OIDC API 명세

개발자가 Keycloak SSO 연동 시 사용해야 하는 API 목록입니다.

> **Base URL**: `http://localhost:8080/realms/Ajou`
> (프로덕션: `https://{keycloak-host}/realms/{realm-name}`)

---

## 목차

1. [Discovery Endpoint](#1-discovery-endpoint)
2. [Authorization Endpoint](#2-authorization-endpoint)
3. [Token Endpoint](#3-token-endpoint)
4. [Token Refresh](#4-token-refresh)
5. [UserInfo Endpoint](#5-userinfo-endpoint)
6. [Token Introspection](#6-token-introspection)
7. [Logout Endpoint](#7-logout-endpoint)
8. [JWKS Endpoint](#8-jwks-endpoint)

---

## 1. Discovery Endpoint

모든 OIDC 엔드포인트 정보를 자동으로 조회합니다.

### Request

```
GET {issuer}/.well-known/openid-configuration
```

### Example

```bash
curl http://localhost:8080/realms/Ajou/.well-known/openid-configuration
```

### Response

```json
{
  "issuer": "http://localhost:8080/realms/Ajou",
  "authorization_endpoint": "http://localhost:8080/realms/Ajou/protocol/openid-connect/auth",
  "token_endpoint": "http://localhost:8080/realms/Ajou/protocol/openid-connect/token",
  "userinfo_endpoint": "http://localhost:8080/realms/Ajou/protocol/openid-connect/userinfo",
  "end_session_endpoint": "http://localhost:8080/realms/Ajou/protocol/openid-connect/logout",
  "introspection_endpoint": "http://localhost:8080/realms/Ajou/protocol/openid-connect/token/introspect",
  "jwks_uri": "http://localhost:8080/realms/Ajou/protocol/openid-connect/certs",
  "grant_types_supported": ["authorization_code", "refresh_token", ...],
  "response_types_supported": ["code", "id_token", ...],
  "scopes_supported": ["openid", "profile", "email", ...],
  ...
}
```

---

## 2. Authorization Endpoint

사용자를 Keycloak 로그인 페이지로 리다이렉트합니다.

### Request

```
GET {issuer}/protocol/openid-connect/auth
```

### Query Parameters

| 파라미터 | 필수 | 설명 | 예시 |
|---------|------|------|------|
| `client_id` | ✅ | Keycloak에서 발급받은 Client ID | `oidc-demo` |
| `redirect_uri` | ✅ | 로그인 성공 후 code를 받을 URL (Keycloak에 등록 필수) | `http://localhost:8081/callback` |
| `response_type` | ✅ | 응답 타입 | `code` |
| `scope` | ✅ | 요청할 권한 범위 (openid 필수) | `openid profile email` |
| `state` | ⭐권장 | CSRF 방지용 랜덤 값. 콜백에서 검증 필요 | `abc123xyz` |
| `nonce` | 선택 | ID Token 리플레이 공격 방지용 | `nonce123` |
| `prompt` | 선택 | 로그인 동작 제어 | `login`, `consent`, `none` |
| `login_hint` | 선택 | 사전 입력할 사용자명 | `user@example.com` |
| `ui_locales` | 선택 | 로그인 페이지 언어 | `ko`, `en` |

### Example

```
http://localhost:8080/realms/Ajou/protocol/openid-connect/auth
  ?client_id=oidc-demo
  &redirect_uri=http%3A%2F%2Flocalhost%3A8081%2Fcallback
  &response_type=code
  &scope=openid%20profile%20email
  &state=random_csrf_token_123
```

### Response

로그인 성공 시 `redirect_uri`로 302 리다이렉트:

```
HTTP/1.1 302 Found
Location: http://localhost:8081/callback?code=abc123&state=random_csrf_token_123&session_state=xxx
```

### Callback Query Parameters

| 파라미터 | 설명 |
|---------|------|
| `code` | 일회용 인가 코드 (유효시간 약 1분) |
| `state` | 요청 시 보낸 값 그대로 반환 (검증 필요) |
| `session_state` | Keycloak 세션 상태 |

### Error Response

```
http://localhost:8081/callback?error=access_denied&error_description=User%20denied%20access
```

| 에러 코드 | 설명 |
|----------|------|
| `invalid_request` | 필수 파라미터 누락 |
| `unauthorized_client` | Client가 이 grant type 사용 불가 |
| `access_denied` | 사용자가 동의 거부 |
| `invalid_scope` | 잘못된 scope |

---

## 3. Token Endpoint

Authorization Code를 Access Token으로 교환합니다.

### Request

```
POST {issuer}/protocol/openid-connect/token
Content-Type: application/x-www-form-urlencoded
```

### Form Parameters (Authorization Code Flow)

| 파라미터 | 필수 | 설명 | 예시 |
|---------|------|------|------|
| `grant_type` | ✅ | Grant 타입 | `authorization_code` |
| `client_id` | ✅ | Client ID | `oidc-demo` |
| `client_secret` | ✅* | Client Secret (*Confidential Client인 경우) | `xxx` |
| `redirect_uri` | ✅ | Authorization 요청 시와 **정확히 동일**해야 함 | `http://localhost:8081/callback` |
| `code` | ✅ | 콜백에서 받은 인가 코드 | `abc123` |

### Example (cURL)

```bash
curl -X POST "http://localhost:8080/realms/Ajou/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=authorization_code" \
  -d "client_id=oidc-demo" \
  -d "client_secret=UBTwML878miQAzuy2qDXfB3JmUSk6ayK" \
  -d "redirect_uri=http://localhost:8081/callback" \
  -d "code=받은코드"
```

### Example (Python)

```python
import requests

response = requests.post(
    "http://localhost:8080/realms/Ajou/protocol/openid-connect/token",
    data={
        "grant_type": "authorization_code",
        "client_id": "oidc-demo",
        "client_secret": "UBTwML878miQAzuy2qDXfB3JmUSk6ayK",
        "redirect_uri": "http://localhost:8081/callback",
        "code": "받은코드"
    }
)
tokens = response.json()
```

### Success Response (200 OK)

```json
{
  "access_token": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...",
  "expires_in": 300,
  "refresh_expires_in": 1800,
  "refresh_token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "token_type": "Bearer",
  "id_token": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...",
  "not-before-policy": 0,
  "session_state": "aeb1c628-c33c-4ff5-ad19-3bc276e55639",
  "scope": "openid profile email"
}
```

### Response Fields

| 필드 | 설명 |
|-----|------|
| `access_token` | API 호출 시 사용할 Bearer 토큰 (JWT) |
| `expires_in` | access_token 만료 시간 (초) |
| `refresh_token` | access_token 갱신용 토큰 |
| `refresh_expires_in` | refresh_token 만료 시간 (초) |
| `id_token` | 사용자 정보가 담긴 JWT (scope에 openid 포함 시) |
| `token_type` | 토큰 타입 (항상 `Bearer`) |
| `scope` | 부여된 scope |

### Error Response (400 Bad Request)

```json
{
  "error": "invalid_grant",
  "error_description": "Code not valid"
}
```

| 에러 코드 | 설명 |
|----------|------|
| `invalid_grant` | 코드가 만료되었거나 이미 사용됨 |
| `invalid_client` | client_id 또는 client_secret이 잘못됨 |
| `invalid_request` | 필수 파라미터 누락 |
| `unauthorized_client` | Client가 이 grant type 사용 불가 |

---

## 4. Token Refresh

Refresh Token으로 새 Access Token을 발급받습니다.

### Request

```
POST {issuer}/protocol/openid-connect/token
Content-Type: application/x-www-form-urlencoded
```

### Form Parameters

| 파라미터 | 필수 | 설명 | 예시 |
|---------|------|------|------|
| `grant_type` | ✅ | Grant 타입 | `refresh_token` |
| `client_id` | ✅ | Client ID | `oidc-demo` |
| `client_secret` | ✅* | Client Secret | `xxx` |
| `refresh_token` | ✅ | 이전에 받은 refresh_token | `eyJ...` |

### Example (cURL)

```bash
curl -X POST "http://localhost:8080/realms/Ajou/protocol/openid-connect/token" \
  -H "Content-Type: application/x-www-form-urlencoded" \
  -d "grant_type=refresh_token" \
  -d "client_id=oidc-demo" \
  -d "client_secret=UBTwML878miQAzuy2qDXfB3JmUSk6ayK" \
  -d "refresh_token=eyJhbGciOiJIUzI1NiIs..."
```

### Success Response (200 OK)

```json
{
  "access_token": "eyJhbGciOiJSUzI1NiIs...(새 토큰)",
  "expires_in": 300,
  "refresh_expires_in": 1800,
  "refresh_token": "eyJhbGciOiJIUzI1NiIs...(새 refresh_token)",
  "token_type": "Bearer",
  "id_token": "eyJhbGciOiJSUzI1NiIs...",
  "scope": "openid profile email"
}
```

> ⚠️ **주의**: refresh_token도 새로 발급되므로 저장해야 합니다.

---

## 5. UserInfo Endpoint

Access Token으로 사용자 정보를 조회합니다.

### Request

```
GET {issuer}/protocol/openid-connect/userinfo
Authorization: Bearer {access_token}
```

### Example (cURL)

```bash
curl -X GET "http://localhost:8080/realms/Ajou/protocol/openid-connect/userinfo" \
  -H "Authorization: Bearer eyJhbGciOiJSUzI1NiIs..."
```

### Example (Python)

```python
import requests

response = requests.get(
    "http://localhost:8080/realms/Ajou/protocol/openid-connect/userinfo",
    headers={"Authorization": f"Bearer {access_token}"}
)
userinfo = response.json()
```

### Success Response (200 OK)

```json
{
  "sub": "41533fd6-b247-43b0-b58b-426dee75a20c",
  "email_verified": true,
  "name": "Lee Hyunje",
  "preferred_username": "guswp320",
  "given_name": "Lee",
  "family_name": "Hyunje",
  "email": "guswp320@ajou.ac.kr"
}
```

### Response Fields

| 필드 | 설명 |
|-----|------|
| `sub` | 사용자 고유 ID (UUID) |
| `preferred_username` | 사용자명 |
| `name` | 전체 이름 |
| `given_name` | 이름 (First name) |
| `family_name` | 성 (Last name) |
| `email` | 이메일 |
| `email_verified` | 이메일 인증 여부 |

### Error Response (401 Unauthorized)

```json
{
  "error": "invalid_token",
  "error_description": "Token is not active"
}
```

---

## 6. Token Introspection

토큰의 유효성을 검증합니다. (주로 Resource Server에서 사용)

### Request

```
POST {issuer}/protocol/openid-connect/token/introspect
Content-Type: application/x-www-form-urlencoded
Authorization: Basic {base64(client_id:client_secret)}
```

### Form Parameters

| 파라미터 | 필수 | 설명 |
|---------|------|------|
| `token` | ✅ | 검증할 토큰 (access_token 또는 refresh_token) |
| `token_type_hint` | 선택 | `access_token` 또는 `refresh_token` |

### Example (cURL)

```bash
curl -X POST "http://localhost:8080/realms/Ajou/protocol/openid-connect/token/introspect" \
  -u "oidc-demo:UBTwML878miQAzuy2qDXfB3JmUSk6ayK" \
  -d "token=eyJhbGciOiJSUzI1NiIs..."
```

### Success Response - Active Token (200 OK)

```json
{
  "exp": 1769060191,
  "iat": 1769059891,
  "jti": "28351636e-3d15-43ac-b9d1-a44622faaee7",
  "iss": "http://localhost:8080/realms/Ajou",
  "aud": "account",
  "sub": "41533fd6-b247-43b0-b58b-426dee75a20c",
  "typ": "Bearer",
  "azp": "oidc-demo",
  "session_state": "aeb1c628-c33c-4ff5-ad19-3bc276e55639",
  "name": "Lee Hyunje",
  "email": "guswp320@ajou.ac.kr",
  "preferred_username": "guswp320",
  "email_verified": true,
  "active": true,
  "scope": "openid profile email",
  "client_id": "oidc-demo",
  "username": "guswp320"
}
```

### Response - Inactive Token

```json
{
  "active": false
}
```

> **`active: true`** 이면 토큰이 유효함

---

## 7. Logout Endpoint

Keycloak 세션을 종료합니다.

### 방법 1: GET (브라우저 리다이렉트)

```
GET {issuer}/protocol/openid-connect/logout
```

### Query Parameters

| 파라미터 | 필수 | 설명 |
|---------|------|------|
| `id_token_hint` | ⭐권장 | 발급받았던 id_token |
| `post_logout_redirect_uri` | 선택 | 로그아웃 후 이동할 URL (Keycloak에 등록 필요) |
| `client_id` | 선택 | id_token_hint 없을 때 사용 |

### Example

```
http://localhost:8080/realms/Ajou/protocol/openid-connect/logout
  ?id_token_hint=eyJhbGciOiJSUzI1NiIs...
  &post_logout_redirect_uri=http://localhost:8081/
```

### 방법 2: POST (Backchannel Logout)

```
POST {issuer}/protocol/openid-connect/logout
Content-Type: application/x-www-form-urlencoded
Authorization: Basic {base64(client_id:client_secret)}
```

### Form Parameters

| 파라미터 | 필수 | 설명 |
|---------|------|------|
| `refresh_token` | ✅ | 로그아웃할 세션의 refresh_token |

### Example (cURL)

```bash
curl -X POST "http://localhost:8080/realms/Ajou/protocol/openid-connect/logout" \
  -u "oidc-demo:UBTwML878miQAzuy2qDXfB3JmUSk6ayK" \
  -d "refresh_token=eyJhbGciOiJIUzI1NiIs..."
```

### Success Response

```
HTTP/1.1 204 No Content
```

---

## 8. JWKS Endpoint

ID Token / Access Token 서명 검증용 공개키를 조회합니다.

### Request

```
GET {issuer}/protocol/openid-connect/certs
```

### Example (cURL)

```bash
curl http://localhost:8080/realms/Ajou/protocol/openid-connect/certs
```

### Response

```json
{
  "keys": [
    {
      "kid": "qnTS9kToyyWAuoImjl2wbMKxwsKgSFec0u1O0tIflV8",
      "kty": "RSA",
      "alg": "RS256",
      "use": "sig",
      "n": "base64url_encoded_modulus",
      "e": "AQAB"
    }
  ]
}
```

### 사용 예시 (Python - JWT 검증)

```python
import jwt
import requests

# JWKS 조회
jwks = requests.get(
    "http://localhost:8080/realms/Ajou/protocol/openid-connect/certs"
).json()

# JWT 검증
from jwt import PyJWKClient
jwks_client = PyJWKClient("http://localhost:8080/realms/Ajou/protocol/openid-connect/certs")
signing_key = jwks_client.get_signing_key_from_jwt(id_token)

decoded = jwt.decode(
    id_token,
    signing_key.key,
    algorithms=["RS256"],
    audience="oidc-demo",
    issuer="http://localhost:8080/realms/Ajou"
)
```

---

## JWT Token 구조 (참고)

### Access Token Claims

```json
{
  "exp": 1769060191,
  "iat": 1769059891,
  "auth_time": 1769059891,
  "jti": "unique-token-id",
  "iss": "http://localhost:8080/realms/Ajou",
  "aud": "account",
  "sub": "41533fd6-b247-43b0-b58b-426dee75a20c",
  "typ": "Bearer",
  "azp": "oidc-demo",
  "session_state": "session-uuid",
  "acr": "1",
  "allowed-origins": ["http://localhost:8081", "http://localhost:8082"],
  "realm_access": {
    "roles": ["offline_access", "default-roles-ajou", "uma_authorization"]
  },
  "resource_access": {
    "account": {
      "roles": ["manage-account", "manage-account-links", "view-profile"]
    }
  },
  "scope": "openid profile email",
  "email_verified": true,
  "name": "Lee Hyunje",
  "preferred_username": "guswp320",
  "given_name": "Lee",
  "family_name": "Hyunje",
  "email": "guswp320@ajou.ac.kr"
}
```

### ID Token Claims

```json
{
  "exp": 1769060191,
  "iat": 1769059891,
  "auth_time": 1769059891,
  "jti": "unique-token-id",
  "iss": "http://localhost:8080/realms/Ajou",
  "aud": "oidc-demo",
  "sub": "41533fd6-b247-43b0-b58b-426dee75a20c",
  "typ": "ID",
  "azp": "oidc-demo",
  "session_state": "session-uuid",
  "at_hash": "access-token-hash",
  "acr": "1",
  "email_verified": true,
  "name": "Lee Hyunje",
  "preferred_username": "guswp320",
  "given_name": "Lee",
  "family_name": "Hyunje",
  "email": "guswp320@ajou.ac.kr"
}
```

### 주요 Claim 설명

| Claim | 설명 |
|-------|------|
| `iss` | 토큰 발급자 (Keycloak issuer URI) |
| `sub` | 사용자 고유 ID |
| `aud` | 토큰 대상 (audience) |
| `exp` | 만료 시간 (Unix timestamp) |
| `iat` | 발급 시간 (Unix timestamp) |
| `auth_time` | 실제 인증 시간 |
| `azp` | Authorized Party (Client ID) |
| `acr` | Authentication Context Class Reference |
| `realm_access.roles` | Realm 레벨 역할 |
| `resource_access.{client}.roles` | Client 레벨 역할 |

---

## 에러 코드 요약

| 에러 코드 | HTTP 상태 | 설명 |
|----------|----------|------|
| `invalid_request` | 400 | 필수 파라미터 누락 |
| `invalid_client` | 401 | Client 인증 실패 |
| `invalid_grant` | 400 | code/refresh_token 만료 또는 무효 |
| `invalid_token` | 401 | Access Token 무효 |
| `unauthorized_client` | 400 | Client가 해당 작업 권한 없음 |
| `access_denied` | 403 | 접근 거부 |
| `invalid_scope` | 400 | 잘못된 scope 요청 |
