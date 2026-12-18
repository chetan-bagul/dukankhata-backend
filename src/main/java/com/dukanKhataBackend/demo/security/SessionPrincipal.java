
package com.dukanKhataBackend.demo.security;

import java.io.Serializable;
import java.security.Principal;

public record SessionPrincipal(
        Long userId,
        String email
) implements Principal, Serializable {

    private static final long serialVersionUID = 1L;

    @Override
    public String getName() {
        return email;
    }
}
