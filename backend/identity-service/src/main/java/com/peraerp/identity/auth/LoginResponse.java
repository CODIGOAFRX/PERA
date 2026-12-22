package com.peraerp.identity.auth;

import java.util.List;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        boolean companySelectionRequired,
        List<CompanyOption> companies,
        boolean otpRequired
) {
    public LoginResponse(String token, String type, long ttl, boolean select, List<CompanyOption> companies) {
        this(token,type,ttl,select,companies,false);
    }
    public static LoginResponse selectionRequired(List<CompanyOption> companies) {
        return new LoginResponse(null, null, 0, true, companies);
    }
}
