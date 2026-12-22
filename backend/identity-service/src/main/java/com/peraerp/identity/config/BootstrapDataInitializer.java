package com.peraerp.identity.config;

import com.peraerp.identity.access.Permission;
import com.peraerp.identity.access.PermissionRepository;
import com.peraerp.identity.access.Role;
import com.peraerp.identity.access.RoleRepository;
import com.peraerp.identity.access.UserCompany;
import com.peraerp.identity.access.UserCompanyRepository;
import com.peraerp.identity.company.Company;
import com.peraerp.identity.company.CompanyRepository;
import com.peraerp.identity.company.CompanySettings;
import com.peraerp.identity.company.CompanySettingsRepository;
import com.peraerp.identity.user.AppUser;
import com.peraerp.identity.user.AppUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class BootstrapDataInitializer implements ApplicationRunner {

    private static final List<String> TENANT_PERMISSIONS = List.of(
            "companies:manage", "users:manage", "customers:read", "customers:write",
            "suppliers:read", "suppliers:write", "products:read", "products:write",
            "documents:read", "documents:write", "quotes:read", "quotes:write",
            "finance:read", "finance:write", "accounting:read", "accounting:write",
            "company-settings:read", "company-settings:write", "numbering:read", "numbering:write",
            "verifactu:read", "verifactu:write",
            "currencies:read", "currencies:write", "taxes:read", "taxes:write",
            "pricing:read", "pricing:write", "packaging:read", "packaging:write",
            "workflows:read", "workflows:manage", "workflows:execute",
            "logistics:read", "logistics:write", "logistics:manage", "logistics:dispatch",
            "freight:read", "freight:write",
            "inventory:read", "inventory:write", "inventory:scan", "purchases:read", "purchases:write",
            "claims:read", "claims:write", "agenda:read", "agenda:write", "commissions:read", "commissions:write",
            "pos:read", "pos:sell",
            "history:read", "history:export", "alerts:read", "alerts:manage", "alerts:acknowledge",
            "license:read", "license:manage"
    );
    private static final List<String> PLATFORM_PERMISSIONS = List.of("platform:companies:manage");
    private static final List<RoleDefinition> ROLE_DEFINITIONS = List.of(
            new RoleDefinition("OWNER", "Propietario", TENANT_PERMISSIONS),
            new RoleDefinition("ADMIN", "Administrador", TENANT_PERMISSIONS),
            new RoleDefinition("ECONOMY", "Economía", List.of(
                    "customers:read", "products:read", "documents:read", "documents:write",
                    "quotes:read", "quotes:write", "finance:read", "finance:write",
                    "accounting:read", "accounting:write",
                    "company-settings:read", "numbering:read", "verifactu:read", "currencies:read",
                    "pricing:read", "taxes:read", "claims:read", "claims:write", "agenda:read", "agenda:write",
                    "commissions:read", "commissions:write", "pos:read")),
            new RoleDefinition("LOGISTICS", "Logística y procesos", List.of(
                    "customers:read", "suppliers:read", "suppliers:write", "products:read",
                    "company-settings:read", "currencies:read", "workflows:read", "workflows:manage",
                    "workflows:execute", "logistics:read", "logistics:write", "logistics:manage",
                    "logistics:dispatch", "freight:read", "freight:write",
                    "inventory:read", "inventory:write", "inventory:scan", "purchases:read", "purchases:write",
                    "claims:read", "claims:write", "agenda:read", "agenda:write", "packaging:read")),
            new RoleDefinition("CATALOG", "Catálogo y maestros", List.of(
                    "customers:read", "products:read", "products:write", "company-settings:read",
                    "currencies:read", "taxes:read", "taxes:write", "pricing:read", "pricing:write",
                    "packaging:read", "packaging:write", "agenda:read", "agenda:write")),
            // Perfiles de puesto: solo ven su aplicación (el TPV o el almacén desde el móvil). Leen
            // productos y los datos de la empresa para identificar artículos e imprimir tickets y etiquetas.
            new RoleDefinition("CASHIER", "Caja (TPV)", List.of(
                    "pos:sell", "products:read", "company-settings:read")),
            new RoleDefinition("WAREHOUSE", "Almacén (operario)", List.of(
                    "inventory:read", "inventory:scan", "products:read", "packaging:read", "company-settings:read"))
    );

    private final CompanyRepository companyRepository;
    private final CompanySettingsRepository companySettingsRepository;
    private final AppUserRepository userRepository;
    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final UserCompanyRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final DemoProperties demoProperties;

    @Value("${pera.bootstrap.admin-password}")
    private String adminPassword;

    @Value("${pera.bootstrap.demo-users:false}")
    private boolean demoUsers;

    public BootstrapDataInitializer(CompanyRepository companyRepository,
                                    CompanySettingsRepository companySettingsRepository,
                                    AppUserRepository userRepository,
                                    PermissionRepository permissionRepository, RoleRepository roleRepository,
                                    UserCompanyRepository membershipRepository, PasswordEncoder passwordEncoder,
                                    DemoProperties demoProperties) {
        this.companyRepository = companyRepository;
        this.companySettingsRepository = companySettingsRepository;
        this.userRepository = userRepository;
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
        this.membershipRepository = membershipRepository;
        this.passwordEncoder = passwordEncoder;
        this.demoProperties = demoProperties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!demoUsers && (adminPassword == null || adminPassword.isBlank() || adminPassword.length() < 15
                || !com.peraerp.identity.user.PasswordPolicy.fitsBcrypt(adminPassword))) {
            throw new IllegalStateException("Define una contraseña inicial de al menos 15 caracteres y hasta 72 bytes.");
        }
        Company company = companyRepository.findByCodeIgnoreCase("DEMO")
                .orElseGet(() -> companyRepository.save(new Company("DEMO", "PERA ERP Demo", "B00000000")));
        companySettingsRepository.findByCompanyId(company.getId())
                .orElseGet(() -> companySettingsRepository.save(CompanySettings.defaults(company.getId(), company.getName())));

        Map<String, Permission> permissions = new LinkedHashMap<>();
        TENANT_PERMISSIONS.forEach(code -> permissions.put(code, permissionRepository.findByCode(code)
                .orElseGet(() -> permissionRepository.save(new Permission(code, code)))));
        PLATFORM_PERMISSIONS.forEach(code -> permissionRepository.findByCode(code)
                .orElseGet(() -> permissionRepository.save(new Permission(code, code))));

        Map<String, Role> roles = ensureRoles(company, permissions);

        ensureDemoUser(company, roles.get("OWNER"), "admin", "Propietario", "admin@pera-erp.local", demoUsers);
        if (demoUsers) {
            ensureDemoUser(company, roles.get("ADMIN"), "administracion", "Administración", "administracion@pera-erp.local", false);
            ensureDemoUser(company, roles.get("ECONOMY"), "economia", "Equipo de economía", "economia@pera-erp.local", false);
            ensureDemoUser(company, roles.get("LOGISTICS"), "logistica", "Equipo de logística", "logistica@pera-erp.local", false);
            ensureDemoUser(company, roles.get("CATALOG"), "catalogo", "Equipo de catálogo", "catalogo@pera-erp.local", false);
            ensureDemoUser(company, roles.get("CASHIER"), "cajero1", "Lucía Martín · Caja", "cajero1@pera-erp.local", false);
            ensureDemoUser(company, roles.get("CASHIER"), "cajero2", "Andrés Gil · Caja", "cajero2@pera-erp.local", false);
            ensureDemoUser(company, roles.get("WAREHOUSE"), "almacen1", "Iván Rojas · Almacén", "almacen1@pera-erp.local", false);
            ensureDemoUser(company, roles.get("WAREHOUSE"), "almacen2", "Sara Pino · Almacén", "almacen2@pera-erp.local", false);
        }

        if (demoProperties.enabled()) {
            ensurePublicDemo(permissions);
        }
    }

    /**
     * Empresa y visitante de la demo pública. El visitante es administrador para poder recorrer
     * todas las pantallas; lo que no debe hacer lo frena la pasarela por la marca del token. Su
     * contraseña es aleatoria y nadie la conoce: se entra solo por /api/v1/auth/demo.
     */
    private void ensurePublicDemo(Map<String, Permission> permissions) {
        Company company = companyRepository.findByCodeIgnoreCase(demoProperties.companyCode())
                .orElseGet(() -> companyRepository.save(new Company(demoProperties.companyCode(),
                        demoProperties.companyName(), demoProperties.companyTaxId())));
        companySettingsRepository.findByCompanyId(company.getId())
                .orElseGet(() -> companySettingsRepository.save(CompanySettings.defaults(company.getId(), company.getName())));
        Map<String, Role> roles = ensureRoles(company, permissions);

        AppUser visitor = userRepository.findByUsernameIgnoreCase(demoProperties.username())
                .orElseGet(() -> userRepository.save(new AppUser(demoProperties.username(),
                        passwordEncoder.encode(UUID.randomUUID().toString()), demoProperties.displayName(),
                        demoProperties.username() + "@demo.pera-erp.local")));
        UserCompany membership = membershipRepository.findByUserIdAndCompanyId(visitor.getId(), company.getId())
                .orElseGet(() -> new UserCompany(visitor, company.getId()));
        membership.replaceRoles(Set.of(roles.get("ADMIN")));
        membership.setActive(true);
        membershipRepository.save(membership);
    }

    private Map<String, Role> ensureRoles(Company company, Map<String, Permission> permissions) {
        Map<String, Role> roles = new LinkedHashMap<>();
        for (RoleDefinition definition : ROLE_DEFINITIONS) {
            Role role = roleRepository.findByCompanyIdAndCodeIgnoreCase(company.getId(), definition.code())
                    .orElseGet(() -> new Role(company.getId(), definition.code(), definition.name()));
            role.replacePermissions(definition.permissions().stream().map(permissions::get).toList());
            roles.put(definition.code(), roleRepository.save(role));
        }
        return roles;
    }

    private void ensureDemoUser(Company company, Role role, String username, String displayName, String email,
                                boolean synchronizeRole) {
        AppUser user = userRepository.findByUsernameIgnoreCase(username)
                .orElseGet(() -> userRepository.save(new AppUser(username, passwordEncoder.encode(adminPassword),
                        displayName, email)));
        var existing = membershipRepository.findByUserIdAndCompanyId(user.getId(), company.getId());
        UserCompany membership = existing.orElseGet(() -> new UserCompany(user, company.getId()));
        if (existing.isEmpty() || synchronizeRole) {
            membership.replaceRoles(Set.of(role));
            membership.setActive(true);
            membershipRepository.save(membership);
        }
    }

    private record RoleDefinition(String code, String name, List<String> permissions) {
    }
}
