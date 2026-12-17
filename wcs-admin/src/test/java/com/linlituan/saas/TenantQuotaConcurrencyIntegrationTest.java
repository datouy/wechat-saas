package com.linlituan.saas;

import com.linlituan.saas.auth.UserAdminDtos;
import com.linlituan.saas.auth.UserAdminService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class TenantQuotaConcurrencyIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private UserAdminService users;

    @AfterEach void clearContext() { TenantContext.clear(); }

    @Test
    void concurrentStaffCreationCannotExceedQuota() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Tenant tenant = new Tenant();
        tenant.setCode("quota-" + suffix);
        tenant.setName("配额并发测试");
        tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(3600));
        tenant.setMaxStaff(1);
        tenants.saveAndFlush(tenant);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> attempts = List.of(
                    executor.submit(() -> createStaff(tenant, "one-" + suffix, ready, start)),
                    executor.submit(() -> createStaff(tenant, "two-" + suffix, ready, start)));
            ready.await();
            start.countDown();
            long succeeded = 0;
            for (Future<Boolean> attempt : attempts) if (attempt.get()) succeeded++;
            assertEquals(1, succeeded);
        }
        assertEquals(1, users.list(tenant.getId()).size());
    }

    private boolean createStaff(Tenant tenant, String username, CountDownLatch ready, CountDownLatch start)
            throws InterruptedException {
        TenantContext.set(new TenantContext.Context(999L, tenant.getId(), "quota-test", "OWNER"));
        try {
            ready.countDown();
            start.await();
            users.create(tenant.getId(), new UserAdminDtos.CreateRequest(username, "password-123",
                    "并发员工", "MANAGER", null, List.of()));
            return true;
        } catch (ApiException ex) {
            assertEquals("TENANT_QUOTA", ex.getCode());
            return false;
        } finally {
            TenantContext.clear();
        }
    }
}
