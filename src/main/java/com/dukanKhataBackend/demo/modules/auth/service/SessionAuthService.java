
package com.dukanKhataBackend.demo.modules.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;

import com.dukanKhataBackend.demo.security.SessionPrincipal;

import com.dukanKhataBackend.demo.modules.auth.dto.request.LoginRequest;
import com.dukanKhataBackend.demo.modules.auth.dto.response.LoginResponse;

import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.modules.user.mapper.UserMapper;

import java.util.Locale;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
public class SessionAuthService {

    private final AuthenticationManager authenticationManager;

    private final UserRepository userRepository;

    private final UserMapper userMapper;

    private final SecurityContextRepository securityContextRepository;

    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;

    private final CsrfTokenRepository csrfTokenRepository;

    public LoginResponse login(
            LoginRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response
    ) {

        String email = loginRequest.getEmail()
                .trim()
                .toLowerCase(Locale.ROOT);

        String password = loginRequest.getPassword();

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {

            throw new BadCredentialsException(
                    "Invalid email or password"
            );
        }

        // Step 1: Verify credentials

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                email,
                                password
                        )
                );

        // Step 2: Retrieve authenticated user

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new BadCredentialsException(
                                "Invalid email or password"
                        )
                );

        // Step 3: Create minimal session principal

        SessionPrincipal principal =
                new SessionPrincipal(
                        user.getId(),
                        user.getEmail()
                );

        // Step 4: Create authenticated security token

        Authentication sessionAuthentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        null,
                        authentication.getAuthorities()
                );

        // Step 5: Protect against session fixation

        sessionAuthenticationStrategy.onAuthentication(
                sessionAuthentication,
                request,
                response
        );

        // Step 6: Create security context

        SecurityContext context =
                SecurityContextHolder.createEmptyContext();

        context.setAuthentication(sessionAuthentication);

        SecurityContextHolder.setContext(context);

        // Step 7: Save authentication in Redis-backed session

        securityContextRepository.saveContext(
                context,
                request,
                response
        );

        // Step 8: Remove previous CSRF token

        csrfTokenRepository.saveToken(
                null,
                request,
                response
        );

        // Step 9: Return user information

        return LoginResponse.builder()
                .user(userMapper.toResponse(user))
                .sessionTimeout(
                        request.getSession(false)
                                .getMaxInactiveInterval()
                )
                .build();
    }
}
