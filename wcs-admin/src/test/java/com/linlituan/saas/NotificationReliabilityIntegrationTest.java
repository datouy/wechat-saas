package com.linlituan.saas;

import com.linlituan.saas.common.NotificationRequested;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.wechat.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(NotificationReliabilityIntegrationTest.SmsConfig.class)
class NotificationReliabilityIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private NotificationCenterService center;
    @Autowired private NotificationDeliveryRepository deliveries;
    @Autowired private NotificationDeliveryRepository repository;
    @Autowired private UnifiedNotificationRepository notifications;
    @Autowired private WechatGateway wechat;
    @Autowired private WechatSubscriptionService subscriptions;
    @Autowired private com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private OrderNotificationListener orderNotifications;
    @Autowired private CountingSms sms;

    @Test
    void orderNotificationIsQueuedOnlyAfterParentTransactionCommits() {
        Tenant tenant = new Tenant(); tenant.setCode("notification-after-commit"); tenant.setName("提交后通知");
        tenant.setStatus("ACTIVE"); tenant.setExpiresAt(Instant.now().plusSeconds(86400)); tenants.saveAndFlush(tenant);
        Member member = new Member(); member.setTenantId(tenant.getId()); member.setOpenid("after-commit-openid");
        member.setNickname("提交后通知会员"); member.setPhone("13800000000"); member.setPoints(0L);
        member.setTotalSpentCent(0L); member.setOrderCount(0); members.saveAndFlush(member);

        Order order = new Order();
        order.setId(9_000_001L);
        order.setTenantId(tenant.getId());
        order.setMemberId(member.getId());
        order.setOrderNo("AFTER-COMMIT-ORDER");
        order.setPayAmountCent(1_200L);

        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> {
                    members.findByIdAndTenantIdForUpdate(member.getId(), tenant.getId()).orElseThrow();
                    orderNotifications.onPaid(order);
                    assertTrue(notifications.findTop100ByTenantIdAndMemberIdOrderByCreatedAtDesc(
                            tenant.getId(), member.getId()).isEmpty());
                });

        assertTrue(notifications.findTop100ByTenantIdAndMemberIdOrderByCreatedAtDesc(
                        tenant.getId(), member.getId()).stream()
                .anyMatch(item -> "orderPaid".equals(item.getEventCode())));
    }

    @Test
    void failedDeliveryPersistsBackoffAndTwoWorkersOnlyClaimOnce() throws Exception {
        Tenant tenant = new Tenant(); tenant.setCode("notification-reliability"); tenant.setName("通知测试");
        tenant.setStatus("ACTIVE"); tenant.setExpiresAt(Instant.now().plusSeconds(86400)); tenants.saveAndFlush(tenant);
        Member member = new Member(); member.setTenantId(tenant.getId()); member.setOpenid("notification-openid");
        member.setNickname("通知会员"); member.setPhone("13800000000"); member.setPoints(0L);
        member.setTotalSpentCent(0L); member.setOrderCount(0); members.saveAndFlush(member);
        var view = center.send(new NotificationRequested(tenant.getId(), member.getId(), "test",
                "测试通知", "通知内容", "", List.of("SMS")));
        Long id = view.deliveries().get(0).id();
        NotificationDeliveryWorker first = worker(); NotificationDeliveryWorker second = worker();
        sms.mode.set("FAIL");
        first.processOne(id);
        var failed = deliveries.findById(id).orElseThrow();
        assertEquals("FAILED", failed.getStatus()); assertEquals(1, failed.getAttempts());
        assertNotNull(failed.getNextAttemptAt()); assertNull(failed.getClaimOwner());

        failed.setNextAttemptAt(Instant.now().minusSeconds(1)); deliveries.saveAndFlush(failed);
        sms.mode.set("SUCCESS"); sms.calls.set(0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> a = pool.submit(() -> first.processOne(id));
            Future<?> b = pool.submit(() -> second.processOne(id));
            a.get(10, TimeUnit.SECONDS); b.get(10, TimeUnit.SECONDS);
        } finally { pool.shutdownNow(); }
        assertEquals(1, sms.calls.get());
        var sent = deliveries.findById(id).orElseThrow();
        assertEquals("SENT", sent.getStatus()); assertEquals(2, sent.getAttempts());
        assertNotNull(sent.getIdempotencyKey());
    }

    @Test
    void expiredLeaseCanBeRecoveredWithoutStaleWorkerOverwritingIt() {
        Tenant tenant = new Tenant(); tenant.setCode("notification-lease"); tenant.setName("通知租约");
        tenant.setStatus("ACTIVE"); tenant.setExpiresAt(Instant.now().plusSeconds(86400)); tenants.saveAndFlush(tenant);
        Member member = new Member(); member.setTenantId(tenant.getId()); member.setOpenid("lease-openid");
        member.setNickname("通知会员"); member.setPhone("13800000000"); member.setPoints(0L);
        member.setTotalSpentCent(0L); member.setOrderCount(0); members.saveAndFlush(member);
        var view = center.send(new NotificationRequested(tenant.getId(), member.getId(), "test",
                "租约恢复", "通知内容", "", List.of("SMS")));
        Long id = view.deliveries().get(0).id();
        var row = deliveries.findById(id).orElseThrow();
        row.setStatus("SENDING"); row.setClaimOwner("crashed-worker"); row.setClaimedAt(Instant.now().minusSeconds(180));
        deliveries.saveAndFlush(row);
        sms.mode.set("SUCCESS"); sms.calls.set(0);
        worker().process();
        var recovered = deliveries.findById(id).orElseThrow();
        assertEquals("SENT", recovered.getStatus(), recovered.getErrorMessage()); assertEquals(1, recovered.getAttempts());
        assertEquals(1, sms.calls.get());
    }

    private NotificationDeliveryWorker worker() {
        return new NotificationDeliveryWorker(repository, notifications, members, wechat, subscriptions,
                sms, objectMapper, transactionManager);
    }

    static class CountingSms implements SmsGateway {
        final AtomicInteger calls = new AtomicInteger();
        final java.util.concurrent.atomic.AtomicReference<String> mode = new java.util.concurrent.atomic.AtomicReference<>("FAIL");
        @Override public String send(String phone, String content) {
            calls.incrementAndGet();
            if ("FAIL".equals(mode.get())) throw new IllegalStateException("短信网关失败");
            return "sms-test-id";
        }
    }
    @TestConfiguration static class SmsConfig {
        @Bean @Primary CountingSms countingSms() { return new CountingSms(); }
    }
}
