package com.linlituan.saas;

import com.linlituan.saas.tenant.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SubscriptionLifecycleIntegrationTest {
    @Autowired private ServicePlanRepository plans;
    @Autowired private TenantRepository tenants;
    @Autowired private TenantSubscriptionRepository subscriptions;
    @Autowired private TenantSubscriptionInvoiceRepository invoices;
    @Autowired private TenantSubscriptionService service;

    @Test
    void trialRenewalGraceAndExpiryFormAClosedLifecycle() {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        ServicePlan plan = new ServicePlan();
        plan.setCode("LIFE-" + suffix); plan.setName("生命周期测试"); plan.setPriceCent(10_000L);
        plan.setBillingMonths(1); plan.setTrialDays(5); plan.setGraceDays(2); plan.setActive(true);
        plans.saveAndFlush(plan);
        Tenant tenant = new Tenant();
        tenant.setCode("life-" + suffix.toLowerCase()); tenant.setName("生命周期租户");
        tenant.setStatus("ACTIVE"); tenant.setPlanCode(plan.getCode());
        tenants.saveAndFlush(tenant);

        TenantSubscription trial = service.initialize(tenant, plan.getCode(), null);
        assertEquals("TRIAL", trial.getStatus());
        assertTrue(tenant.getExpiresAt().isAfter(Instant.now().plus(4, ChronoUnit.DAYS)));

        var invoice = service.issueRenewalInvoice(tenant.getId(),
                new TenantSubscriptionService.IssueInvoiceRequest(2, "测试公司", null, "billing@example.com"));
        assertEquals(20_000L, invoice.amountCent());
        assertEquals("ISSUED", invoice.status());
        var paid = service.markInvoicePaid(tenant.getId(), invoice.id(),
                new TenantSubscriptionService.InvoicePaymentRequest("https://example.com/invoice.pdf"));
        assertEquals("PAID", paid.status());
        TenantSubscription active = subscriptions.findByTenantId(tenant.getId()).orElseThrow();
        assertEquals("ACTIVE", active.getStatus());
        assertTrue(active.getCurrentPeriodEnd().isAfter(Instant.now().plus(50, ChronoUnit.DAYS)));

        active.setAutoRenew(true);
        active.setCurrentPeriodEnd(Instant.now().minus(1, ChronoUnit.MINUTES));
        active.setGraceEndsAt(null);
        subscriptions.saveAndFlush(active);
        Instant now = Instant.now();
        assertEquals(1, service.reconcileDue(now, 100).changed());
        assertEquals("GRACE", subscriptions.findByTenantId(tenant.getId()).orElseThrow().getStatus());
        assertTrue(subscriptions.findDue(now, PageRequest.of(0, 100)).stream()
                .noneMatch(item -> item.getTenantId().equals(tenant.getId())));
        assertTrue(invoices.findByTenantIdOrderByCreatedAtDesc(tenant.getId()).stream()
                .anyMatch(item -> item.getRenewalKey().startsWith("auto-")));
        assertEquals("ACTIVE", tenants.findById(tenant.getId()).orElseThrow().getStatus());

        active = subscriptions.findByTenantId(tenant.getId()).orElseThrow();
        active.setCurrentPeriodEnd(now.minus(3, ChronoUnit.DAYS));
        active.setGraceEndsAt(now.minus(1, ChronoUnit.SECONDS));
        subscriptions.saveAndFlush(active);
        assertEquals(1, service.reconcileDue(now, 100).changed());
        assertEquals("EXPIRED", subscriptions.findByTenantId(tenant.getId()).orElseThrow().getStatus());
        assertEquals("SUSPENDED", tenants.findById(tenant.getId()).orElseThrow().getStatus());
        assertTrue(subscriptions.findDue(now, PageRequest.of(0, 100)).stream()
                .noneMatch(item -> item.getTenantId().equals(tenant.getId())));
    }
}
