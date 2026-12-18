package com.dukanKhataBackend.demo.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public class SessionActivityFilter
        extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        HttpSession session =
                request.getSession(false);

        if (session != null
                && authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal()
                instanceof SessionPrincipal) {

            response.setHeader(
                    "X-Session-Timeout",
                    String.valueOf(
                            session.getMaxInactiveInterval()
                    )
            );
        }

        filterChain.doFilter(request, response);
    }
}