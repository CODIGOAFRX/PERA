package com.peraerp.sales.config;

import com.peraerp.platform.security.JwtPermissionGrantedAuthoritiesConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/internal/v1/accounting/invoices", "/internal/v1/inventory/deliveries", "/internal/v1/support-mail").permitAll()
                        .requestMatchers("/api/v1/connections/**").hasAnyRole("OWNER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/commissions/**", "/api/v1/commission-rules/**").hasAuthority("commissions:read")
                        .requestMatchers("/api/v1/commissions/**", "/api/v1/commission-rules/**").hasAuthority("commissions:write")
                        .requestMatchers(HttpMethod.POST, "/api/v1/documents/*/fiscal-route", "/api/v1/documents/*/fiscal-route/resolution").hasAuthority("verifactu:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/documents/**").hasAuthority("documents:read")
                        .requestMatchers("/api/v1/documents/**").hasAuthority("documents:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/billing/**").hasAuthority("documents:read")
                        .requestMatchers("/api/v1/billing/**").hasAuthority("documents:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/quotes/**").hasAuthority("quotes:read")
                        .requestMatchers("/api/v1/quotes/**").hasAuthority("quotes:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/sales-dashboard/**").hasAuthority("documents:read")
                        // Quien hace documentos tiene que poder elegir la serie (y ver si pide número), aunque no pueda cambiarla.
                        .requestMatchers(HttpMethod.GET, "/api/v1/numbering-schemes/**").hasAnyAuthority("numbering:read", "documents:read")
                        .requestMatchers("/api/v1/numbering-schemes/**").hasAuthority("numbering:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/verifactu-settings/**").hasAuthority("verifactu:read")
                        .requestMatchers("/api/v1/verifactu-settings/**").hasAuthority("verifactu:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/verifactu-records/**").hasAuthority("verifactu:read")
                        .requestMatchers("/api/v1/verifactu-records/**").hasAuthority("verifactu:write")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))).build();
    }
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new JwtPermissionGrantedAuthoritiesConverter());
        return converter;
    }
    @Bean JwtDecoder jwtDecoder(@Value("${pera.jwt.secret}") String secret, @Value("${PERA_JWT_ISSUER:pera-erp}") String issuer,
            @Value("${IDENTITY_SERVICE_URL:http://127.0.0.1:8081}") String identityUrl) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(com.peraerp.platform.security.PeraTokenValidator.create(issuer));
        return new com.peraerp.platform.security.SessionDecoder(decoder, identityUrl);
    }
}
