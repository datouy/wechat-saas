package com.linlituan.saas;

import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wechat_saas_platform_bootstrap_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false",
        "app.bootstrap.enabled=true",
        "app.bootstrap.platform-username=boot-admin",
        "app.bootstrap.platform-password=boot-password-123",
        "app.bootstrap.platform-display-name=首启管理员"
})
@ActiveProfiles("test")
class PlatformBootstrapIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private UserAccountRepository users;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void productionStyleEmptyDatabaseGetsInitialPlatformAdministrator() {
        var platform = tenants.findByCode("t-platform").orElseThrow();
        var admin = users.findByTenantIdAndUsername(platform.getId(), "boot-admin").orElseThrow();
        assertEquals("PLATFORM_ADMIN", admin.getRole());
        assertEquals("ACTIVE", admin.getStatus());
        assertTrue(passwordEncoder.matches("boot-password-123", admin.getPasswordHash()));
    }
}
