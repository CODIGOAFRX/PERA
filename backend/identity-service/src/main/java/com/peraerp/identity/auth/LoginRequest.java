package com.peraerp.identity.auth;

import jakarta.validation.constraints.NotBlank;

import jakarta.validation.constraints.Size;
import java.util.UUID;

public record LoginRequest(
        @NotBlank @Size(max = 254) String username,
        @NotBlank @Size(max = 72) String password,
        UUID companyId,
        @Size(max = 32) String otp
) {
    public LoginRequest(String username, String password, UUID companyId) {
        this(username, password, companyId, null);
    }
}
