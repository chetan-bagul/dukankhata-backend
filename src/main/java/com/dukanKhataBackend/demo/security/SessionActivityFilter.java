package com.dukanKhataBackend.demo.security;

import com.dukanKhataBackend.demo.modules.user.repository.UserRepository;
import com.dukanKhataBackend.demo.modules.user.enums.Role;
import com.dukanKhataBackend.demo.modules.user.enums.UserStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class SessionActivityFilter extends OncePerRequestFilter {

    private final UserRepository users;
    private final int timeout;

    public SessionActivityFilter(UserRepository users, int timeout) {
        this.users = users;
        this.timeout = timeout;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        HttpSession session = request.getSession(false);

        if (authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof SessionPrincipal principal) {
            var user = users.findById(principal.userId()).orElse(null);
            boolean expired = session != null && session.getMaxInactiveInterval() != timeout
                    && System.currentTimeMillis() - session.getLastAccessedTime() >= timeout * 1000L;
            boolean revoked = expired || user == null || user.getStatus() != UserStatus.ACTIVE
                    || user.getCredentialVersion() != principal.credentialVersion();
            if (revoked || user.getRole() != Role.OWNER) {
                SecurityContextHolder.clearContext();
                if (session != null) session.invalidate();
                response.setStatus(revoked ? 401 : 403);
                response.setContentType("application/json");
                response.getWriter().write(revoked
                        ? "{\"success\":false,\"message\":\"Authentication required\",\"data\":null}"
                        : "{\"success\":false,\"message\":\"Access denied\",\"data\":null}");
                return;
            }
            if (session != null && session.getMaxInactiveInterval() != timeout) {
                session.setMaxInactiveInterval(timeout);
            }
            response.setHeader("X-Session-Timeout", String.valueOf(timeout));
        }

        filterChain.doFilter(request, response);
    }
}
