package com.peraerp.platform.security;

import org.springframework.security.oauth2.jwt.*;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;

/** Validate locally first. Never accept a session when identity is unavailable. */
public final class SessionDecoder implements JwtDecoder {
    private final JwtDecoder decoder;
    private final URI endpoint;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    public SessionDecoder(JwtDecoder decoder, String identityUrl) {
        this.decoder = decoder;
        endpoint = URI.create(identityUrl + "/api/v1/auth/session");
    }

    @Override public Jwt decode(String token) {
        Jwt jwt = decoder.decode(token);
        if (jwt.getId()==null || Boolean.TRUE.equals(jwt.getClaimAsBoolean("enroll_only")))
            throw new BadJwtException("Sesión limitada");
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(3))
                .header("Authorization","Bearer " + token).build();
        try {
            if (client.send(request,HttpResponse.BodyHandlers.discarding()).statusCode()==204) return jwt;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException unavailable) {
            throw new JwtException("Identidad no disponible", unavailable);
        }
        throw new BadJwtException("Sesión cerrada");
    }
}
