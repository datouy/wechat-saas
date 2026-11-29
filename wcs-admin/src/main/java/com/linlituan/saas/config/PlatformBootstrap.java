package com.linlituan.saas.config;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "app.bootstrap.enabled", havingValue = "true")
public class PlatformBootstrap implements ApplicationRunner {
    private final Environment environment;
    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;

    public PlatformBootstrap(Environment environment, TenantRepository tenants,
                             UserAccountRepository users, PasswordEncoder passwordEncoder) {
        this.environment = environment;
        this.tenants = tenants;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String tenantCode = environment.getProperty("app.bootstrap.platform-code", "t-platform");
        Tenant platform = tenants.findByCode(tenantCode).orElseGet(() -> {
            Tenant created = new Tenant();
            created.setCode(tenantCode);
            created.setName(environment.getProperty("app.bootstrap.platform-name", "平台运营"));
            created.setStatus("ACTIVE");
            return tenants.save(created);
        });

        if (users.existsByTenantIdAndRoleAndStatus(platform.getId(), "PLATFORM_ADMIN", "ACTIVE")) {
            return;
        }

        String username = environment.getProperty("app.bootstrap.platform-username", "").trim();
        String password = environment.getProperty("app.bootstrap.platform-password", "");
        String displayName = environment.getProperty("app.bootstrap.platform-display-name", "平台管理员").trim();
        if (username.isBlank() || password.length() < 12 || displayName.isBlank()) {
            throw new IllegalStateException("生产环境缺少首个平台管理员配置：请设置 "
                    + "APP_BOOTSTRAP_PLATFORM_USERNAME 和至少 12 位的 APP_BOOTSTRAP_PLATFORM_PASSWORD");
        }
        if (users.findByTenantIdAndUsername(platform.getId(), username).isPresent()) {
            throw new IllegalStateException("平台初始化用户名已被其他账号占用: " + username);
        }

        UserAccount admin = new UserAccount();
        admin.setTenantId(platform.getId());
        admin.setUsername(username);
        admin.setDisplayName(displayName);
        admin.setRole("PLATFORM_ADMIN");
        admin.setStatus("ACTIVE");
        admin.setPasswordHash(passwordEncoder.encode(password));
        users.save(admin);
    }
}
