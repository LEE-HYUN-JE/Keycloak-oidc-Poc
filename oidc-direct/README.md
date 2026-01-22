# oidc-direct

OIDC Authorization Code Flow를 **프레임워크 의존 없이** 직접 구현한 모듈입니다.

Python, Node.js, Go 등 다른 언어로 Keycloak SSO를 연동할 때 참고할 수 있습니다.

---

## 포트

- **8081**

---

## 엔드포인트

| URL | 설명 |
|-----|------|
| `/` | 엔드포인트 목록 |
| `/login` | 로그인 시작 (Keycloak으로 리다이렉트) |
| `/callback` | 콜백 (Keycloak이 code 전달) |
| `/token-info` | 토큰 정보 확인 |
| `/userinfo` | 사용자 정보 조회 |
| `/logout` | 로그아웃 |

---

## 실행

```bash
# 프로젝트 루트에서
./gradlew :oidc-direct:bootRun
```

---

## OIDC 흐름 상세

### STEP 1: 로그인 시작

브라우저를 Keycloak Authorization Endpoint로 리다이렉트:

```
GET {issuer}/protocol/openid-connect/auth
    ?client_id=oidc-demo
    &redirect_uri=http://localhost:8081/callback
    &response_type=code
    &scope=openid profile email
    &state={random_csrf_token}
```

### STEP 2: 콜백 수신

Keycloak이 로그인 성공 후 리다이렉트:

```
GET /callback?code={authorization_code}&state={state}
```

### STEP 3: 토큰 교환

백엔드에서 Token Endpoint로 POST:

```
POST {issuer}/protocol/openid-connect/token
Content-Type: application/x-www-form-urlencoded

grant_type=authorization_code
&client_id=oidc-demo
&client_secret={secret}
&redirect_uri=http://localhost:8081/callback
&code={authorization_code}
```

응답:
```json
{
  "access_token": "eyJ...",
  "id_token": "eyJ...",
  "refresh_token": "eyJ...",
  "expires_in": 300
}
```

### STEP 4: UserInfo 조회 (선택)

```
GET {issuer}/protocol/openid-connect/userinfo
Authorization: Bearer {access_token}
```

---

## 다른 언어 예시

### Python

```python
import requests

# 토큰 교환
response = requests.post(
    "http://localhost:8080/realms/Ajou/protocol/openid-connect/token",
    data={
        "grant_type": "authorization_code",
        "client_id": "oidc-demo",
        "client_secret": "your-secret",
        "redirect_uri": "http://localhost:8081/callback",
        "code": "받은코드"
    }
)
tokens = response.json()

# UserInfo
userinfo = requests.get(
    "http://localhost:8080/realms/Ajou/protocol/openid-connect/userinfo",
    headers={"Authorization": f"Bearer {tokens['access_token']}"}
).json()
```

### cURL

```bash
curl -X POST "http://localhost:8080/realms/Ajou/protocol/openid-connect/token" \
  -d "grant_type=authorization_code" \
  -d "client_id=oidc-demo" \
  -d "client_secret=your-secret" \
  -d "redirect_uri=http://localhost:8081/callback" \
  -d "code=받은코드"
```

---

## API 상세 명세

👉 **[KEYCLOAK-API.md](./KEYCLOAK-API.md)** 참조

- Authorization Endpoint
- Token Endpoint
- Token Refresh
- UserInfo Endpoint
- Token Introspection
- Logout Endpoint
- JWKS Endpoint
