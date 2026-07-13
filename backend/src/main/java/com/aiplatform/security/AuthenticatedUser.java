package com.aiplatform.security;

import java.security.Principal;

public record AuthenticatedUser(Long id, String nickname, String role) implements Principal {
    @Override
    public String getName() {
        return "student-" + id;
    }
}
