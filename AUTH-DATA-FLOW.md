# Auth module data flow

PostgreSQL stores user accounts and BCrypt password hashes. Redis stores HTTP sessions, including the CSRF token and, after login, the security context with the user ID, email, and granted authorities. The browser sends the session ID in the `DUKAN_SESSION` cookie.

```mermaid
sequenceDiagram
    actor Browser
    participant Security as Spring Security and Spring Session
    participant Controller as AuthController
    participant Service as Auth services
    participant DB as PostgreSQL
    participant Redis
    participant API as Protected API

    Browser->>Security: GET /api/v1/auth/csrf
    Security->>Controller: Supply CSRF token
    Controller-->>Security: Token and header name
    Security->>Redis: Save token in HTTP session
    Security-->>Browser: 200, token, header name, and session cookie if new

    opt New account
        Browser->>Security: POST /api/v1/auth/register with cookie and CSRF header
        Security->>Controller: Forward registration after CSRF validation
        Controller->>Service: Register name, email, and password
        Service->>DB: Check normalized email for duplicates
        Service->>DB: Save active OWNER account with BCrypt hash
        Service-->>Controller: User profile
        Controller-->>Browser: 201 Created and user profile
    end

    Browser->>Security: POST /api/v1/auth/login with cookie and CSRF header
    Security->>Controller: Forward login after CSRF validation
    Controller->>Service: Authenticate email and password
    Service->>DB: Load account for BCrypt and status checks
    DB-->>Service: Account and password hash
    Service->>DB: Load authenticated user for principal and response
    Service->>Security: Rotate session ID, save security context, clear CSRF token
    Security->>Redis: Persist authenticated session
    Service-->>Controller: User profile and idle timeout in seconds
    Controller-->>Browser: 200 and login response with rotated session cookie

    Browser->>Security: GET /api/v1/users/me with session cookie
    Security->>Redis: Load session and security context
    Security->>API: Forward authenticated request
    API-->>Browser: 200 and user profile

    Browser->>Security: GET /api/v1/auth/csrf with session cookie
    Security->>Redis: Save fresh CSRF token in authenticated session
    Security-->>Browser: 200, fresh token, and header name

    Browser->>Security: POST /api/v1/auth/logout with cookie and fresh CSRF header
    Security->>Redis: Invalidate session
    Security-->>Browser: 200 and clear session cookie
```

- Send the token in the returned header (`X-CSRF-TOKEN`) on POST, PUT, PATCH, and DELETE requests. Login clears the previous token, so fetch a fresh one before the next such request, including logout.
- An authenticated session defaults to 30 minutes of inactivity. A protected GET with a missing or expired session returns `401 Unauthorized`. A request rejected by CSRF validation returns `403 Forbidden`.

Source files include [AuthController](src/main/java/com/dukanKhataBackend/demo/modules/auth/controller/AuthController.java), [AuthServiceImpl](src/main/java/com/dukanKhataBackend/demo/modules/auth/service/impl/AuthServiceImpl.java), [SessionAuthService](src/main/java/com/dukanKhataBackend/demo/modules/auth/service/SessionAuthService.java), [SecurityConfig](src/main/java/com/dukanKhataBackend/demo/config/SecurityConfig.java), and [SessionConfig](src/main/java/com/dukanKhataBackend/demo/config/SessionConfig.java).
