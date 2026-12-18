
package com.dukanKhataBackend.demo.modules.auth.controller;

import com.dukanKhataBackend.demo.common.response.ApiResponse;
import com.dukanKhataBackend.demo.modules.auth.dto.request.LoginRequest;
import com.dukanKhataBackend.demo.modules.auth.dto.request.RegisterRequest;
import com.dukanKhataBackend.demo.modules.auth.dto.response.LoginResponse;
import com.dukanKhataBackend.demo.modules.auth.service.AuthService;
import com.dukanKhataBackend.demo.modules.auth.service.SessionAuthService;
import com.dukanKhataBackend.demo.modules.user.dto.response.UserResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    private final SessionAuthService sessionAuthService;


    // Register new user

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserResponse>> register(
            @Valid @RequestBody RegisterRequest registerRequest
    ) {

        UserResponse user = authService.register(registerRequest);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(
                        ApiResponse.success(
                                "User registered successfully",
                                user
                        )
                );
    }


    // Login using Redis session

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(
            @Valid @RequestBody LoginRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {

        LoginResponse result = sessionAuthService.login(
                loginRequest,
                request,
                response
        );

        return ResponseEntity.ok(
                ApiResponse.success(
                        "Login successful",
                        result
                )
        );
    }


    // Generate CSRF token

    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<Map<String, String>>> csrf(
            CsrfToken csrfToken
    ) {

        Map<String, String> data = Map.of(
                "token", csrfToken.getToken(),
                "headerName", csrfToken.getHeaderName()
        );

        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(
                        ApiResponse.success(
                                "CSRF token generated",
                                data
                        )
                );
    }
}
