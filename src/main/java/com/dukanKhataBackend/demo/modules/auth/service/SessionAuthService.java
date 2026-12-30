package com.dukanKhataBackend.demo.modules.auth.service;

import com.dukanKhataBackend.demo.modules.auth.dto.request.LoginRequest;
import com.dukanKhataBackend.demo.modules.auth.dto.response.LoginResponse;
import com.dukanKhataBackend.demo.modules.user.entity.User;
import com.dukanKhataBackend.demo.modules.user.mapper.UserMapper;
import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.security.SessionPrincipal;
import com.dukanKhataBackend.demo.security.CustomUserDetails;
import com.dukanKhataBackend.demo.security.OwnerAccess;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.RequiredArgsConstructor;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Signs in an owner and saves their authentication in the HTTP session. */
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
            LoginRequest loginRequest, HttpServletRequest request, HttpServletResponse response) {
        String email = loginRequest.getEmail().trim().toLowerCase(Locale.ROOT);
        String password = loginRequest.getPassword();
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("Invalid email or password");
        }

        Authentication verifiedCredentials =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(email, password));
        User user =
                userRepository
                        .findByEmail(email)
                        .orElseThrow(
                                () -> new BadCredentialsException("Invalid email or password"));

        OwnerAccess.requireOwner(user);
        // A concurrent password change must not give old credentials a new session version.
        if (!(verifiedCredentials.getPrincipal() instanceof CustomUserDetails verified)
                || !user.getId().equals(verified.getUser().getId())
                || user.getCredentialVersion() != verified.getUser().getCredentialVersion()) {
            throw new BadCredentialsException("Authentication failed");
        }
        OwnerAccess.requireOwner(verified.getUser());

        // Store the lightweight principal and authorities in the session.
        SessionPrincipal principal = new SessionPrincipal(user.getId(), user.getEmail(), user.getCredentialVersion());
        Authentication sessionAuthentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        principal, null, verifiedCredentials.getAuthorities());
        sessionAuthenticationStrategy.onAuthentication(sessionAuthentication, request, response);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(sessionAuthentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);

        // The client fetches a fresh CSRF token after login.
        csrfTokenRepository.saveToken(null, request, response);

        return LoginResponse.builder()
                .user(userMapper.toResponse(user))
                .sessionTimeout(request.getSession(false).getMaxInactiveInterval())
                .build();
    }
}
