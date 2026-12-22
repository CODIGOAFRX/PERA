package com.peraerp.platform.security;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import static org.assertj.core.api.Assertions.assertThat;

class PeraTokenValidatorTest {
    private Jwt.Builder session() {
        return Jwt.withTokenValue("fixture").header("alg","HS256").issuer("pera-erp")
                .subject(UUID.randomUUID().toString()).claim("company_id", UUID.randomUUID().toString())
                .audience(List.of("pera-api")).expiresAt(Instant.now().plusSeconds(600));
    }

    @Test void requiresIssuerAudienceExpiryAndTenant() {
        var validator = PeraTokenValidator.create("pera-erp");
        assertThat(validator.validate(session().build()).hasErrors()).isFalse();
        assertThat(validator.validate(session().issuer("another").build()).hasErrors()).isTrue();
        assertThat(validator.validate(session().audience(List.of("another")).build()).hasErrors()).isTrue();
        assertThat(validator.validate(session().claims(c -> c.remove("exp")).build()).hasErrors()).isTrue();
        assertThat(validator.validate(session().expiresAt(Instant.now().minusSeconds(300)).build()).hasErrors()).isTrue();
        assertThat(validator.validate(session().claim("company_id","invalid").build()).hasErrors()).isTrue();
    }
}
