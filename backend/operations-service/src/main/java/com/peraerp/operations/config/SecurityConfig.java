package com.peraerp.operations.config;

import com.peraerp.platform.security.JwtPermissionGrantedAuthoritiesConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/workflow-templates/**", "/api/v1/work-executions/**")
                        .hasAuthority("workflows:read")
                        .requestMatchers("/api/v1/workflow-templates/**").hasAuthority("workflows:manage")
                        .requestMatchers("/api/v1/work-executions/**").hasAuthority("workflows:execute")
                        .requestMatchers(HttpMethod.POST, "/api/v1/freight-rates/simulate")
                        .hasAuthority("freight:read")
                        .requestMatchers(HttpMethod.GET, "/api/v1/freight-rates/**")
                        .hasAuthority("freight:read")
                        .requestMatchers("/api/v1/freight-rates/**").hasAuthority("freight:write")
                        .requestMatchers(HttpMethod.POST, "/api/v1/shipments/*/freight/resolve")
                        .access(AuthorizationManagers.allOf(
                                AuthorityAuthorizationManager.<RequestAuthorizationContext>hasAuthority("freight:write"),
                                AuthorizationManagers.anyOf(
                                        AuthorityAuthorizationManager.<RequestAuthorizationContext>hasAuthority("logistics:write"),
                                        AuthorityAuthorizationManager.<RequestAuthorizationContext>hasAuthority("logistics:manage"))))
                        .requestMatchers(HttpMethod.POST, "/api/v1/shipments/*/transitions/**")
                        .hasAuthority("logistics:dispatch")
                        .requestMatchers(HttpMethod.GET, "/api/v1/carriers/**", "/api/v1/vehicles/**",
                                "/api/v1/delivery-routes/**", "/api/v1/shipments/**")
                        .hasAuthority("logistics:read")
                        .requestMatchers("/api/v1/carriers/**", "/api/v1/vehicles/**",
                                "/api/v1/delivery-routes/**", "/api/v1/shipments/**")
                        .hasAnyAuthority("logistics:write", "logistics:manage")
                        // Punto interno: lo llama finance-service con la clave de servicio, que comprueba el controlador.
                        .requestMatchers(HttpMethod.POST, "/internal/v1/inventory/pos-sync").permitAll()
                        // El operario de almacén registra entradas y retiradas desde el móvil sin poder ajustar ni traspasar.
                        .requestMatchers(HttpMethod.POST, "/api/v1/stock-movements/scan")
                        .hasAnyAuthority("inventory:scan", "inventory:write")
                        // Quien coloca la mercancía puede anotar dónde la ha dejado.
                        .requestMatchers(HttpMethod.PUT, "/api/v1/stock-levels/location")
                        .hasAnyAuthority("inventory:scan", "inventory:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/warehouses/**", "/api/v1/stock-levels/**",
                                "/api/v1/stock-movements/**", "/api/v1/sales-deliveries/**")
                        .hasAuthority("inventory:read")
                        .requestMatchers("/api/v1/warehouses/**", "/api/v1/stock-levels/**",
                                "/api/v1/stock-movements/**", "/api/v1/sales-deliveries/**")
                        .hasAuthority("inventory:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/purchase-documents/**")
                        .hasAuthority("purchases:read")
                        .requestMatchers("/api/v1/purchase-documents/**").hasAuthority("purchases:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/claims/**", "/api/v1/claim-catalog/**")
                        .hasAuthority("claims:read")
                        .requestMatchers("/api/v1/claims/**", "/api/v1/claim-catalog/**").hasAuthority("claims:write")
                        .requestMatchers(HttpMethod.GET, "/api/v1/agenda-entries/**", "/api/v1/agenda-entry-types/**",
                                "/api/v1/contacts/**")
                        .hasAuthority("agenda:read")
                        .requestMatchers("/api/v1/agenda-entries/**", "/api/v1/agenda-entry-types/**",
                                "/api/v1/contacts/**")
                        .hasAuthority("agenda:write")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(server -> server.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .build();
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new JwtPermissionGrantedAuthoritiesConverter());
        return converter;
    }

    @Bean
    JwtDecoder jwtDecoder(@Value("${pera.jwt.secret}") String secret, @Value("${PERA_JWT_ISSUER:pera-erp}") String issuer,
            @Value("${IDENTITY_SERVICE_URL:http://127.0.0.1:8081}") String identityUrl) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(com.peraerp.platform.security.PeraTokenValidator.create(issuer));
        return new com.peraerp.platform.security.SessionDecoder(decoder, identityUrl);
    }
}
