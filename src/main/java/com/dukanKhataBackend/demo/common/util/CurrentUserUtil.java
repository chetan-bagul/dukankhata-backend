
package com.dukanKhataBackend.demo.common.util;

import com.dukanKhataBackend.demo.security.SessionPrincipal;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import org.springframework.stereotype.Component;

@Component
public class CurrentUserUtil {

    public Long getCurrentUserId() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        // Check whether the user is authenticated

        if (authentication == null
                || !authentication.isAuthenticated()) {

            throw new AuthenticationCredentialsNotFoundException(
                    "Authentication required"
            );
        }

        // Retrieve user ID from session principal

        if (authentication.getPrincipal()
                instanceof SessionPrincipal principal) {

            return principal.userId();
        }

        throw new AuthenticationCredentialsNotFoundException(
                "Invalid authenticated session"
        );
    }
}
