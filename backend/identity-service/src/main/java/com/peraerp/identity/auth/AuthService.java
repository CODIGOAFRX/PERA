package com.peraerp.identity.auth;

import com.peraerp.identity.access.UserCompany;
import com.peraerp.identity.access.UserCompanyRepository;
import com.peraerp.identity.company.Company;
import com.peraerp.identity.company.CompanyRepository;
import com.peraerp.identity.config.JwtProperties;
import com.peraerp.identity.user.AppUser;
import com.peraerp.identity.user.AppUserRepository;
import com.peraerp.identity.user.PasswordPolicy;
import com.peraerp.platform.domain.AuthenticationFailedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final UserCompanyRepository membershipRepository;
    private final CompanyRepository companyRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final AccountSecurity security;
    private volatile String timingEqualizerHash;

    public AuthService(AppUserRepository userRepository, UserCompanyRepository membershipRepository,
                       CompanyRepository companyRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, JwtProperties jwtProperties, AccountSecurity security) {
        this.security = security;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.companyRepository = companyRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        AppUser user = userRepository.findByUsernameIgnoreCase(request.username())
                .filter(AppUser::isActive)
                .orElse(null);
        // Hash even for unknown users so response time does not reveal which usernames exist.
        // Passwords over BCrypt's 72-byte limit can never have been stored; still hash to keep timing uniform.
        boolean fits = PasswordPolicy.fitsBcrypt(request.password());
        boolean passwordMatches = passwordEncoder.matches(fits ? request.password() : "",
                user == null ? timingEqualizerHash() : user.getPasswordHash()) && fits;
        if (user == null || !passwordMatches) {
            throw new AuthenticationFailedException("Usuario o contraseña incorrectos.");
        }

        security.lock(user.getId(), user.getPasswordHash());
        boolean needsOtp = security.enabled(user.getId());
        if (needsOtp && (request.otp() == null || request.otp().isBlank())) {
            return new LoginResponse(null, null, 0, false, List.of(), true);
        }
        List<UserCompany> memberships = membershipRepository.findAllByUserIdAndActiveTrue(user.getId());
        if (memberships.isEmpty()) {
            throw new AuthenticationFailedException("El usuario no tiene empresas activas asignadas.");
        }

        if (request.companyId() == null && memberships.size() > 1) {
            if (needsOtp) security.verify(user.getId(), request.otp(), false);
            return LoginResponse.selectionRequired(companyOptions(memberships));
        }

        UserCompany selected = request.companyId() == null
                ? memberships.getFirst()
                : memberships.stream()
                .filter(membership -> membership.getCompanyId().equals(request.companyId()))
                .findFirst()
                .orElseThrow(() -> new AuthenticationFailedException("El usuario no puede acceder a la empresa indicada."));

        Company company = companyRepository.findById(selected.getCompanyId())
                .filter(Company::isActive)
                .orElseThrow(() -> new AuthenticationFailedException("La empresa seleccionada no está activa."));

        if (needsOtp) security.verify(user.getId(), request.otp(), true);
        String token = jwtService.issue(user, selected);
        return new LoginResponse(token, "Bearer", jwtProperties.ttl().toSeconds(), false,
                List.of(new CompanyOption(company.getId(), company.getCode(), company.getName())));
    }

    /** Alarga la sesión de quien sigue trabajando, con los permisos que tenga ahora. */
    @Transactional
    public LoginResponse renew(UUID userId, UUID companyId, UUID session) {
        Instant now = Instant.now();
        Instant expires = security.extend(session, userId, companyId, now.plus(jwtProperties.ttl()))
                .orElseThrow(() -> new AuthenticationFailedException("La sesión ha terminado. Vuelve a entrar."));
        AppUser user = userRepository.findById(userId).filter(AppUser::isActive)
                .orElseThrow(() -> new AuthenticationFailedException("El usuario no está activo."));
        UserCompany membership = membershipRepository.findAllByUserIdAndActiveTrue(userId).stream()
                .filter(item -> item.getCompanyId().equals(companyId)).findFirst()
                .orElseThrow(() -> new AuthenticationFailedException("El usuario no puede acceder a la empresa indicada."));
        Company company = companyRepository.findById(companyId).filter(Company::isActive)
                .orElseThrow(() -> new AuthenticationFailedException("La empresa seleccionada no está activa."));
        return new LoginResponse(jwtService.renew(user, membership, session, expires), "Bearer",
                java.time.Duration.between(now, expires).toSeconds(), false,
                List.of(new CompanyOption(company.getId(), company.getCode(), company.getName())));
    }

    private String timingEqualizerHash() {
        String hash = timingEqualizerHash;
        if (hash == null) {
            hash = passwordEncoder.encode(UUID.randomUUID().toString());
            timingEqualizerHash = hash;
        }
        return hash;
    }

    private List<CompanyOption> companyOptions(List<UserCompany> memberships) {
        return companyRepository.findAllById(memberships.stream().map(UserCompany::getCompanyId).toList())
                .stream()
                .filter(Company::isActive)
                .map(company -> new CompanyOption(company.getId(), company.getCode(), company.getName()))
                .toList();
    }
}
