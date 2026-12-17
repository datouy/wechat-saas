package com.linlituan.saas;

import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.community.CommunityRepository;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wechat_saas_bootstrap_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=true",
        "app.seed.admin-password=bootstrap-test-password",
        "app.seed.platform-password=bootstrap-platform-password"
})
@ActiveProfiles("test")
class BootstrapIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private UserAccountRepository users;
    @Autowired private CommunityRepository communities;
    @Autowired private PickupPointRepository pickupPoints;

    @Test
    void demoAndPlatformTenantsAreInitializedOnAnEmptyDatabase() {
        var demo = tenants.findByCode("t-default").orElseThrow();
        var platform = tenants.findByCode("t-platform").orElseThrow();
        assertTrue(users.findByTenantIdAndUsername(demo.getId(), "admin").isPresent());
        assertTrue(users.findByTenantIdAndUsername(platform.getId(), "platform").isPresent());
        assertEquals(1, communities.findByTenantIdOrderByCreatedAtDesc(demo.getId()).size());
        assertEquals(1, pickupPoints.findByTenantIdOrderByCreatedAtDesc(demo.getId()).size());
    }
}
