package com.peraerp.identity.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.peraerp.platform.security.JwtPermissionGrantedAuthoritiesConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/v1/auth/login", "/api/v1/auth/demo", "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/api/v1/auth/session","/api/v1/auth/security","/api/v1/auth/factor/**",
                                "/api/v1/auth/logout","/api/v1/auth/password","/api/v1/auth/sessions/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/companies").hasAuthority("platform:companies:manage")
                        .requestMatchers("/api/v1/companies/**").hasAuthority("companies:manage")
                        .requestMatchers("/api/v1/users/**").hasAuthority("users:manage")
                        .requestMatchers("/api/v1/roles/**").hasAuthority("users:manage")
                        .requestMatchers(HttpMethod.GET, "/api/v1/company-settings/**").hasAuthority("company-settings:read")
                        .requestMatchers(HttpMethod.PUT, "/api/v1/company-settings/**").hasAuthority("company-settings:write")
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/company-settings/**").hasAuthority("company-settings:write")
                        .requestMatchers("/api/v1/company-settings/**").denyAll()
                        .anyRequest().access((auth, context) -> new org.springframework.security.authorization.AuthorizationDecision(
                                auth.get().getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt
                                && !Boolean.TRUE.equals(jwt.getClaimAsBoolean("enroll_only")))))
                .oauth2ResourceServer(resourceServer -> resourceServer.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .build();
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new JwtPermissionGrantedAuthoritiesConverter());
        return converter;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey jwtSecretKey(JwtProperties properties) {
        return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey secretKey, JwtProperties properties, com.peraerp.identity.auth.AccountSecurity security) {
        var decoder = NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(com.peraerp.platform.security.PeraTokenValidator.create(properties.issuer()));
        return token -> {
            var jwt = decoder.decode(token);
            if (!security.valid(jwt)) throw new org.springframework.security.oauth2.jwt.BadJwtException("Sesión cerrada");
            return jwt;
        };
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey secretKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
    }
}
