
package com.dukanKhataBackend.demo.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUserUtil {

    private CurrentUserUtil() {
    }

    public static Long getCurrentUserId() {

        return getCurrentPrincipal().userId();
    }

    public static String getCurrentUserEmail() {

        return getCurrentPrincipal().email();
    }

    public static SessionPrincipal getCurrentPrincipal() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()) {

            throw new AuthenticationCredentialsNotFoundException(
                    "Authentication required"
            );
        }

        if (authentication.getPrincipal()
                instanceof SessionPrincipal principal) {

            return principal;
        }

        throw new AuthenticationCredentialsNotFoundException(
                "Invalid authentication session"
        );
    }
}
