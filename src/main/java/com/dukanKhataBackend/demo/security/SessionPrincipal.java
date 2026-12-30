package com.dukanKhataBackend.demo.security;

import java.io.Serializable;
import java.security.Principal;

public record SessionPrincipal(Long userId, String email, long credentialVersion) implements Principal, Serializable {

    public SessionPrincipal(Long userId, String email) {
        this(userId, email, 0L);
    }

    private static final long serialVersionUID = 1L;

    @Override
    public String toString() { return "SessionPrincipal[redacted]"; }

    @Override
    public String getName() {
        return email;
    }
}
