package com.peraerp.gateway;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.server.SecurityWebFilterChain;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
@Configuration
public class SecurityConfig {
    @Bean SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http){
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchange->exchange
                        .pathMatchers("/api/v1/auth/login", "/api/v1/auth/demo", "/public/v1/licenses/**", "/actuator/health/**").permitAll()
                        // Operational endpoints (metrics, config) are for internal scraping, never for end users.
                        .pathMatchers("/actuator/**").denyAll()
                        .pathMatchers("/api/v1/auth/**").authenticated()
                        .anyExchange().access((auth,context) -> auth.<org.springframework.security.authorization.AuthorizationResult>map(value ->
                            new org.springframework.security.authorization.AuthorizationDecision(
                                value.getPrincipal() instanceof Jwt jwt && !Boolean.TRUE.equals(jwt.getClaimAsBoolean("enroll_only"))))
                            .defaultIfEmpty(new org.springframework.security.authorization.AuthorizationDecision(false))))
                .headers(headers->headers
                        .contentTypeOptions(Customizer.withDefaults())
                        .frameOptions(frame->frame.mode(org.springframework.security.web.server.header.XFrameOptionsServerHttpHeadersWriter.Mode.DENY))
                        .referrerPolicy(referrer->referrer.policy(org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy.NO_REFERRER)))
                .oauth2ResourceServer(server->server.jwt(Customizer.withDefaults())).build();
    }
    @Bean ReactiveJwtDecoder reactiveJwtDecoder(@Value("${pera.jwt.secret}") String secret, @Value("${PERA_JWT_ISSUER:pera-erp}") String issuer,
            @Value("${IDENTITY_SERVICE_URL:http://127.0.0.1:8081}") String identityUrl){
        var key=new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256");
        var decoder = NimbusReactiveJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer),
                new JwtClaimValidator<java.util.List<String>>("aud", aud -> aud != null && aud.contains("pera-api")),
                new JwtClaimValidator<java.time.Instant>("exp", java.util.Objects::nonNull)));
        var client = org.springframework.web.reactive.function.client.WebClient.create(identityUrl);
        return token -> decoder.decode(token).flatMap(jwt -> client.get().uri("/api/v1/auth/session")
                .headers(h -> h.setBearerAuth(token))
                .exchangeToMono(response -> response.statusCode().value()==204
                        ? reactor.core.publisher.Mono.just(jwt)
                        : reactor.core.publisher.Mono.error(new BadJwtException("Sesión cerrada")))
                .timeout(java.time.Duration.ofSeconds(3))
                .onErrorMap(e -> !(e instanceof JwtException), e -> new JwtException("Identidad no disponible",e)));
    }
}
