package com.peraerp.identity.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.http.MediaType;
import com.eatthepath.otp.TimeBasedOneTimePasswordGenerator;
import org.apache.commons.codec.binary.Base32;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="PERA_TEST_IDENTITY_DB",matches="pera_qa_[a-f0-9]{32}")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "server.address=127.0.0.1",
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:15432/${PERA_TEST_IDENTITY_DB}",
        "spring.datasource.username=pera",
        "spring.datasource.password=${PERA_TEST_DB_PASSWORD}",
        "PERA_MFA_REQUIRED=true", "pera.bootstrap.demo-users=false", "pera.demo.enabled=false",
        "pera.bootstrap.admin-password=${PERA_TEST_PASSWORD}",
        "pera.jwt.secret=${PERA_TEST_SECRET}", "PERA_MFA_KEY=${PERA_TEST_MFA}"
})
class MandatoryEnrollmentTest {
    @LocalServerPort int port;

    @Test void limitedSessionCannotAccessUsersUntilFreshLoginWithFactor() throws Exception {
        var client=RestClient.create("http://127.0.0.1:"+port+"/api/v1");
        String password=System.getenv("PERA_TEST_PASSWORD");
        var login=Map.of("username","admin","password",password);
        String token=client.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(login).retrieve().body(LoginResponse.class).accessToken();
        assertThatThrownBy(() -> client.get().uri("/users").headers(h->h.setBearerAuth(token))
                .retrieve().toBodilessEntity()).isInstanceOf(HttpClientErrorException.Forbidden.class);
        var setup=client.post().uri("/auth/factor/start").headers(h->h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("password",password)).retrieve().body(Map.class);
        var generator=new TimeBasedOneTimePasswordGenerator();
        var key=new SecretKeySpec(new Base32().decode((String)setup.get("secret")),generator.getAlgorithm());
        String code=generator.generateOneTimePasswordString(key,Instant.now(),Locale.ROOT);
        var response=client.post().uri("/auth/factor/confirm").headers(h->h.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("password",password,"code",code)).retrieve().body(Map.class);
        var codes=(List<?>)response.get("codes");
        assertThat(codes).hasSize(8);
        var challenge=client.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(login).retrieve().body(LoginResponse.class);
        assertThat(challenge.otpRequired()).isTrue();
        assertThat(challenge.accessToken()).isNull();
        var body=new HashMap<>(login);
        body.put("otp",codes.getFirst().toString());
        String full=client.post().uri("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(LoginResponse.class).accessToken();
        assertThat(client.get().uri("/users").headers(h->h.setBearerAuth(full))
                .retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(200);
        assertThatThrownBy(() -> client.post().uri("/auth/factor/disable").headers(h->h.setBearerAuth(full))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("password",password,"code",codes.get(1)))
                .retrieve().toBodilessEntity()).isInstanceOfSatisfying(HttpClientErrorException.class,
                        ex -> assertThat(ex.getStatusCode().value()).isEqualTo(422));
        assertThatThrownBy(() -> client.post().uri("/auth/renew").headers(h->h.setBearerAuth(token))
                .retrieve().toBodilessEntity()).isInstanceOf(HttpClientErrorException.class);
        String renewed=client.post().uri("/auth/renew").headers(h->h.setBearerAuth(full))
                .retrieve().body(LoginResponse.class).accessToken();
        assertThat(client.get().uri("/users").headers(h->h.setBearerAuth(renewed))
                .retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(200);
        client.post().uri("/auth/logout").headers(h->h.setBearerAuth(full)).retrieve().toBodilessEntity();
        assertThatThrownBy(() -> client.get().uri("/users").headers(h->h.setBearerAuth(full))
                .retrieve().toBodilessEntity()).isInstanceOf(HttpClientErrorException.Unauthorized.class);
        assertThatThrownBy(() -> client.get().uri("/users").headers(h->h.setBearerAuth(renewed))
                .retrieve().toBodilessEntity()).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }
}
