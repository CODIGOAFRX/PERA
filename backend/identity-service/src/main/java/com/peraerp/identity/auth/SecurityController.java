package com.peraerp.identity.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

@RestController
@RequestMapping("/api/v1/auth")
public class SecurityController {
    private final AccountSecurity security;

    SecurityController(AccountSecurity security) {
        this.security=security;
    }

    private UUID user(Jwt jwt) {
        if (Boolean.TRUE.equals(jwt.getClaimAsBoolean("demo"))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return UUID.fromString(jwt.getSubject());
    }

    @GetMapping("/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void check() {}

    @GetMapping("/security")
    AccountSecurity.Status status(@AuthenticationPrincipal Jwt jwt) {
        return security.status(user(jwt),UUID.fromString(jwt.getId()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Jwt jwt) {
        security.revoke(UUID.fromString(jwt.getSubject()),UUID.fromString(jwt.getId()),false);
    }

    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@AuthenticationPrincipal Jwt jwt,@PathVariable String id) {
        boolean others=id.equals("others");
        security.revoke(user(jwt),UUID.fromString(others?jwt.getId():id),others);
    }

    record PasswordChange(@NotBlank @Size(max=72) String password,@Size(max=32) String code,
                          @NotBlank @Size(min=15,max=72) String replacement) {}

    @Transactional
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody PasswordChange proof) {
        security.password(user(jwt),UUID.fromString(jwt.getId()),proof.password(),proof.code(),proof.replacement());
    }

    record Proof(@NotBlank @Size(max=72) String password,@Size(max=32) String code) {}

    @Transactional
    @PostMapping("/factor/{operation}")
    public Map<String,Object> change(@AuthenticationPrincipal Jwt jwt,@PathVariable String operation,
                                     @Valid @RequestBody Proof proof) {
        return security.change(user(jwt),UUID.fromString(jwt.getId()),operation,proof.password(),proof.code());
    }
}
