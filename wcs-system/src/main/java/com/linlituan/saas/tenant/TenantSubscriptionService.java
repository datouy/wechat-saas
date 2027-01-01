package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.security.AccessStateCache;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class TenantSubscriptionService {
    private static final Set<String> STATUSES = Set.of("TRIAL", "ACTIVE", "GRACE", "EXPIRED", "CANCELLED");
    private final TenantRepository tenants;
    private final TenantSubscriptionRepository subscriptions;
    private final TenantSubscriptionInvoiceRepository invoices;
    private final ServicePlanService planService;
    private final AccessStateCache accessCache;
    private final AuditService audit;

    public TenantSubscriptionService(TenantRepository tenants, TenantSubscriptionRepository subscriptions,
                                     TenantSubscriptionInvoiceRepository invoices, ServicePlanService planService,
                                     AccessStateCache accessCache, AuditService audit) {
        this.tenants = tenants;
        this.subscriptions = subscriptions;
        this.invoices = invoices;
        this.planService = planService;
        this.accessCache = accessCache;
        this.audit = audit;
    }

    @Transactional
    public TenantSubscription initialize(Tenant tenant, String planCode, Instant explicitEnd) {
        if (subscriptions.findByTenantId(tenant.getId()).isPresent()) return subscriptions.findByTenantId(tenant.getId()).orElseThrow();
        ServicePlan plan = planService.requireActive(planCode);
        applyPlan(tenant, plan);
        Instant now = Instant.now();
        TenantSubscription subscription = new TenantSubscription();
        subscription.setTenantId(tenant.getId());
        subscription.setPlanCode(plan.getCode());
        subscription.setCurrentPeriodStart(now);
        subscription.setAutoRenew(false);
        if (explicitEnd != null) {
            subscription.setStatus(explicitEnd.isAfter(now) ? "ACTIVE" : "EXPIRED");
            subscription.setCurrentPeriodEnd(explicitEnd);
        } else {
            if (plan.getTrialDays() == null || plan.getTrialDays() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "TRIAL_UNAVAILABLE", "该套餐未提供试用，请填写服务到期时间");
            }
            Instant trialEnd = now.plus(plan.getTrialDays(), ChronoUnit.DAYS);
            subscription.setStatus("TRIAL");
            subscription.setTrialEndsAt(trialEnd);
            subscription.setCurrentPeriodEnd(trialEnd);
            tenant.setExpiresAt(trialEnd);
        }
        if (explicitEnd != null) tenant.setExpiresAt(explicitEnd);
        if ("EXPIRED".equals(subscription.getStatus())) tenant.setStatus("SUSPENDED");
        tenants.save(tenant);
        TenantSubscription saved = subscriptions.save(subscription);
        accessCache.evictTenant(tenant.getId());
        return saved;
    }

    @Transactional
    public View view(Long tenantId) {
        Tenant tenant = requireTenantForUpdate(tenantId);
        TenantSubscription subscription = ensureSubscription(tenant);
        ServicePlan plan = planService.ensureForTenant(tenant);
        return View.from(subscription, plan);
    }

    public List<InvoiceView> invoiceList(Long tenantId) {
        requireTenant(tenantId);
        return invoices.findByTenantIdOrderByCreatedAtDesc(tenantId).stream().map(InvoiceView::from).toList();
    }

    @Transactional
    public InvoiceView issueRenewalInvoice(Long tenantId, IssueInvoiceRequest request) {
        Tenant tenant = requireTenantForUpdate(tenantId);
        TenantSubscription subscription = subscriptions.findByTenantIdForUpdate(tenantId)
                .orElseGet(() -> ensureSubscription(tenant));
        ServicePlan plan = planService.requireActive(subscription.getPlanCode());
        int cycles = request == null || request.billingCycles() == null ? 1
                : Math.max(1, Math.min(24, request.billingCycles()));
        Instant now = Instant.now();
        Instant base = subscription.getCurrentPeriodEnd() != null && subscription.getCurrentPeriodEnd().isAfter(now)
                ? subscription.getCurrentPeriodEnd() : now;
        TenantSubscriptionInvoice invoice = new TenantSubscriptionInvoice();
        invoice.setTenantId(tenantId);
        invoice.setSubscriptionId(subscription.getId());
        invoice.setInvoiceNo(number("SAAS", now));
        invoice.setRenewalKey("manual-" + UUID.randomUUID());
        invoice.setPlanCode(plan.getCode());
        invoice.setAmountCent(Math.multiplyExact(plan.getPriceCent(), (long) cycles));
        invoice.setBillingCycles(cycles);
        invoice.setCoverageStart(base);
        invoice.setCoverageEnd(plusMonths(base, (long) plan.getBillingMonths() * cycles));
        invoice.setStatus("ISSUED");
        invoice.setInvoiceTitle(trim(request == null ? null : request.invoiceTitle(), 160) == null
                ? tenant.getName() + " SaaS 服务费" : trim(request.invoiceTitle(), 160));
        invoice.setTaxNo(trim(request == null ? null : request.taxNo(), 64));
        invoice.setEmail(trim(request == null ? null : request.email(), 120));
        invoice.setIssuedAt(now);
        return InvoiceView.from(invoices.save(invoice));
    }

    @Transactional
    public InvoiceView markInvoicePaid(Long tenantId, Long invoiceId, InvoicePaymentRequest request) {
        Tenant tenant = requireTenantForUpdate(tenantId);
        TenantSubscription subscription = subscriptions.findByTenantIdForUpdate(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "SUBSCRIPTION_NOT_FOUND", "租户订阅不存在"));
        TenantSubscriptionInvoice invoice = invoices.findByIdAndTenantIdForUpdate(invoiceId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND", "订阅账单不存在"));
        if ("PAID".equals(invoice.getStatus())) return InvoiceView.from(invoice);
        if (!"ISSUED".equals(invoice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "INVOICE_STATE", "当前账单不能确认收款");
        }
        String paymentChannel = request == null || request.paymentChannel() == null ? ""
                : request.paymentChannel().trim().toUpperCase(java.util.Locale.ROOT);
        String paymentReference = trim(request == null ? null : request.paymentReference(), 120);
        if (paymentChannel.isBlank() || paymentReference == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_REFERENCE",
                    "请填写收款渠道和交易流水号，线下收款也必须有可追溯凭证");
        }
        ServicePlan plan = planService.requireActive(invoice.getPlanCode());
        Instant now = Instant.now();
        Instant base = subscription.getCurrentPeriodEnd() != null && subscription.getCurrentPeriodEnd().isAfter(now)
                ? subscription.getCurrentPeriodEnd() : now;
        Instant end = plusMonths(base, (long) plan.getBillingMonths() * invoice.getBillingCycles());
        invoice.setCoverageStart(base);
        invoice.setCoverageEnd(end);
        invoice.setStatus("PAID");
        invoice.setPaidAt(now);
        invoice.setPaymentChannel(paymentChannel);
        invoice.setPaymentReference(paymentReference);
        invoice.setDownloadUrl(trim(request == null ? null : request.downloadUrl(), 500));
        subscription.setPlanCode(plan.getCode());
        subscription.setStatus("ACTIVE");
        subscription.setCurrentPeriodStart(base);
        subscription.setCurrentPeriodEnd(end);
        subscription.setTrialEndsAt(null);
        subscription.setGraceEndsAt(null);
        applyPlan(tenant, plan);
        tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(end);
        tenants.save(tenant);
        subscriptions.save(subscription);
        accessCache.evictTenant(tenantId);
        InvoiceView saved = InvoiceView.from(invoices.save(invoice));
        audit.recordAsSystem(tenantId, "subscription.invoice.paid", "tenant-subscription-invoice", String.valueOf(invoiceId),
                Map.of("tenantId", tenantId, "amountCent", invoice.getAmountCent(),
                        "paymentChannel", paymentChannel, "paymentReference", paymentReference));
        return saved;
    }

    @Transactional
    public View setAutoRenew(Long tenantId, boolean enabled) {
        Tenant tenant = requireTenantForUpdate(tenantId);
        TenantSubscription subscription = subscriptions.findByTenantIdForUpdate(tenantId)
                .orElseGet(() -> ensureSubscription(tenant));
        subscription.setAutoRenew(enabled);
        TenantSubscription saved = subscriptions.save(subscription);
        audit.recordAsSystem(tenantId, "subscription.auto-billing", "tenant-subscription", String.valueOf(tenantId),
                Map.of("enabled", enabled));
        return View.from(saved, planService.ensureForTenant(tenant));
    }

    @Transactional
    public AuditResult reconcileDue(Instant now, int limit) {
        int changed = 0;
        for (TenantSubscription candidate : subscriptions.findDue(now, PageRequest.of(0, Math.min(100, limit)))) {
            Tenant tenant = requireTenantForUpdate(candidate.getTenantId());
            TenantSubscription subscription = subscriptions.findByTenantIdForUpdate(tenant.getId()).orElse(null);
            if (subscription == null || !STATUSES.contains(subscription.getStatus())) continue;
            ServicePlan plan = planService.ensureForTenant(tenant);
            if (("TRIAL".equals(subscription.getStatus()) || "ACTIVE".equals(subscription.getStatus()))
                    && subscription.getCurrentPeriodEnd() != null && !subscription.getCurrentPeriodEnd().isAfter(now)) {
                if (Boolean.TRUE.equals(subscription.getAutoRenew())) ensureAutoInvoice(subscription, plan, now);
                Instant graceEnd = subscription.getCurrentPeriodEnd().plus(plan.getGraceDays(), ChronoUnit.DAYS);
                if (plan.getGraceDays() > 0 && now.isBefore(graceEnd)) {
                    subscription.setStatus("GRACE");
                    subscription.setGraceEndsAt(graceEnd);
                    if (!"SUSPENDED".equals(tenant.getStatus()) && !"CLOSED".equals(tenant.getStatus())) {
                        tenant.setStatus("ACTIVE");
                        tenant.setExpiresAt(graceEnd);
                    }
                } else {
                    expire(tenant, subscription, now);
                }
                changed++;
            } else if ("GRACE".equals(subscription.getStatus())
                    && subscription.getGraceEndsAt() != null && !subscription.getGraceEndsAt().isAfter(now)) {
                expire(tenant, subscription, now);
                changed++;
            }
        }
        return new AuditResult(changed);
    }

    private void ensureAutoInvoice(TenantSubscription subscription, ServicePlan plan, Instant now) {
        String key = "auto-" + subscription.getId() + "-" + subscription.getCurrentPeriodEnd().toEpochMilli();
        if (invoices.findByRenewalKey(key).isPresent()) return;
        TenantSubscriptionInvoice invoice = new TenantSubscriptionInvoice();
        invoice.setTenantId(subscription.getTenantId());
        invoice.setSubscriptionId(subscription.getId());
        invoice.setInvoiceNo(number("AUTO", now));
        invoice.setRenewalKey(key);
        invoice.setPlanCode(plan.getCode());
        invoice.setAmountCent(plan.getPriceCent());
        invoice.setBillingCycles(1);
        invoice.setCoverageStart(subscription.getCurrentPeriodEnd());
        invoice.setCoverageEnd(plusMonths(subscription.getCurrentPeriodEnd(), plan.getBillingMonths()));
        invoice.setStatus("ISSUED");
        invoice.setInvoiceTitle("自动续费账单");
        invoice.setIssuedAt(now);
        invoices.save(invoice);
    }

    private void expire(Tenant tenant, TenantSubscription subscription, Instant now) {
        subscription.setStatus("EXPIRED");
        subscription.setGraceEndsAt(null);
        tenant.setStatus("SUSPENDED");
        tenant.setExpiresAt(subscription.getCurrentPeriodEnd() == null ? now : subscription.getCurrentPeriodEnd());
        tenants.save(tenant);
        subscriptions.save(subscription);
        accessCache.evictTenant(tenant.getId());
    }

    private TenantSubscription ensureSubscription(Tenant tenant) {
        return subscriptions.findByTenantId(tenant.getId()).orElseGet(() -> {
            ServicePlan plan = planService.ensureForTenant(tenant);
            TenantSubscription subscription = new TenantSubscription();
            subscription.setTenantId(tenant.getId());
            subscription.setPlanCode(plan.getCode());
            Instant start = tenant.getCreatedAt() == null ? Instant.now() : tenant.getCreatedAt();
            subscription.setCurrentPeriodStart(start);
            subscription.setCurrentPeriodEnd(tenant.getExpiresAt());
            boolean expired = tenant.getExpiresAt() != null && !tenant.getExpiresAt().isAfter(Instant.now());
            subscription.setStatus(expired ? "EXPIRED" : "ACTIVE");
            subscription.setAutoRenew(false);
            return subscriptions.save(subscription);
        });
    }

    private Tenant requireTenant(Long tenantId) {
        return tenants.findById(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
    }

    private Tenant requireTenantForUpdate(Long tenantId) {
        return tenants.findByIdForUpdate(tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "租户不存在"));
    }

    private void applyPlan(Tenant tenant, ServicePlan plan) {
        tenant.setPlanCode(plan.getCode());
        tenant.setMaxMembers(plan.getMaxMembers());
        tenant.setMaxProducts(plan.getMaxProducts());
        tenant.setMaxStaff(plan.getMaxStaff());
        tenant.setMaxStores(plan.getMaxStores());
        tenant.setMaxStorageMb(plan.getMaxStorageMb());
    }

    private String number(String prefix, Instant now) {
        String stamp = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").withZone(ZoneOffset.UTC).format(now);
        return prefix + "-" + stamp + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private Instant plusMonths(Instant value, long months) {
        return value.atZone(ZoneOffset.UTC).plusMonths(months).toInstant();
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    public record IssueInvoiceRequest(Integer billingCycles, String invoiceTitle, String taxNo, String email) { }
    public record InvoicePaymentRequest(String downloadUrl, String paymentChannel, String paymentReference) {
        public InvoicePaymentRequest(String downloadUrl) {
            this(downloadUrl, "LEGACY_MANUAL", "legacy-" + java.util.UUID.randomUUID());
        }
    }
    public record AuditResult(int changed) { }
    public record View(Long tenantId, String planCode, String planName, String status,
                       Instant currentPeriodStart, Instant currentPeriodEnd, Instant trialEndsAt,
                       Instant graceEndsAt, Boolean autoRenew, Long priceCent, Integer billingMonths,
                       Integer trialDays, Integer graceDays, Integer maxMembers, Integer maxProducts,
                       Integer maxStaff, Integer maxStores, Integer maxStorageMb) {
        static View from(TenantSubscription subscription, ServicePlan plan) {
            return new View(subscription.getTenantId(), subscription.getPlanCode(), plan.getName(),
                    subscription.getStatus(), subscription.getCurrentPeriodStart(), subscription.getCurrentPeriodEnd(),
                    subscription.getTrialEndsAt(), subscription.getGraceEndsAt(), subscription.getAutoRenew(),
                    plan.getPriceCent(), plan.getBillingMonths(), plan.getTrialDays(), plan.getGraceDays(),
                    plan.getMaxMembers(), plan.getMaxProducts(), plan.getMaxStaff(), plan.getMaxStores(),
                    plan.getMaxStorageMb());
        }
    }
    public record InvoiceView(Long id, String invoiceNo, String planCode, Long amountCent, Integer billingCycles,
                              Instant coverageStart, Instant coverageEnd, String status, String invoiceTitle,
                              String taxNo, String email, String downloadUrl, String paymentChannel,
                              String paymentReference, Instant issuedAt, Instant paidAt) {
        static InvoiceView from(TenantSubscriptionInvoice invoice) {
            return new InvoiceView(invoice.getId(), invoice.getInvoiceNo(), invoice.getPlanCode(),
                    invoice.getAmountCent(), invoice.getBillingCycles(), invoice.getCoverageStart(),
                    invoice.getCoverageEnd(), invoice.getStatus(), invoice.getInvoiceTitle(), invoice.getTaxNo(),
                    invoice.getEmail(), invoice.getDownloadUrl(), invoice.getPaymentChannel(),
                    invoice.getPaymentReference(), invoice.getIssuedAt(), invoice.getPaidAt());
        }
    }
}
