package com.peraerp.identity.auth;

import com.peraerp.identity.access.Permission;
import com.peraerp.identity.access.Role;
import com.peraerp.identity.access.UserCompany;
import com.peraerp.identity.config.JwtProperties;
import com.peraerp.identity.user.AppUser;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtService {

    private final JwtEncoder encoder;
    private final JwtProperties properties;

    private final AccountSecurity security;
    public JwtService(JwtEncoder encoder, JwtProperties properties, AccountSecurity security) {
        this.security = security;
        this.encoder = encoder;
        this.properties = properties;
    }

    public String issue(AppUser user, UserCompany membership) {
        return issue(user, membership, false);
    }

    /** Con {@code demo} el token lleva la marca de visitante de la demo pública (ver DemoAccessService). */
    public String issue(AppUser user, UserCompany membership, boolean demo) {
        Instant now = Instant.now();
        Instant expires = now.plus(properties.ttl());
        return token(user, membership, demo, security.open(user.getId(), membership.getCompanyId(), expires), now, expires);
    }

    /** Token nuevo para una sesión que ya estaba abierta: conserva su identificador, así que cerrarla lo anula igual. */
    String renew(AppUser user, UserCompany membership, UUID session, Instant expires) {
        return token(user, membership, false, session, Instant.now(), expires);
    }

    private String token(AppUser user, UserCompany membership, boolean demo, UUID session, Instant now, Instant expires) {
        Set<String> roles = new LinkedHashSet<>();
        Set<String> permissions = new LinkedHashSet<>();
        for (Role role : membership.getRoles()) {
            roles.add(role.getCode());
            role.getPermissions().stream().map(Permission::getCode).forEach(permissions::add);
        }

        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .id(session.toString())
                .issuer(properties.issuer())
                .audience(java.util.List.of("pera-api"))
                .issuedAt(now)
                .expiresAt(expires)
                .subject(user.getId().toString())
                .claim("username", user.getUsername())
                .claim("display_name", user.getDisplayName())
                .claim("company_id", membership.getCompanyId().toString())
                .claim("roles", roles)
                .claim("permissions", permissions);
        if (!demo && security.enrollOnly(user.getId())) {
            builder.claim("enroll_only",true).claim("roles",java.util.List.of()).claim("permissions",java.util.List.of());
        }
        if (demo) {
            builder.claim("demo", true);
        }
        JwtClaimsSet claims = builder.build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
