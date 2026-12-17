package com.linlituan.saas.tenant;

import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class ServicePlanService {
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{1,47}");
    private final ServicePlanRepository plans;

    public ServicePlanService(ServicePlanRepository plans) { this.plans = plans; }

    public List<View> list(boolean includeInactive) {
        return (includeInactive ? plans.findAll() : plans.findByActiveTrueOrderByPriceCentAscCodeAsc())
                .stream().map(View::from).toList();
    }

    public ServicePlan requireActive(String code) {
        return plans.findByCode(normalize(code))
                .filter(plan -> Boolean.TRUE.equals(plan.getActive()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "PLAN_NOT_FOUND", "套餐不存在或已停用"));
    }

    public ServicePlan ensureForTenant(Tenant tenant) {
        return plans.findByCode(normalize(tenant.getPlanCode())).orElseGet(() -> {
            ServicePlan plan = new ServicePlan();
            plan.setCode(normalize(tenant.getPlanCode()));
            plan.setName(tenant.getPlanCode() + " 历史套餐");
            plan.setDescription("由历史租户配额自动补齐，可随租户套餐重新配置");
            plan.setPriceCent(0L);
            plan.setBillingMonths(1);
            plan.setTrialDays(0);
            plan.setGraceDays(7);
            plan.setMaxMembers(tenant.getMaxMembers());
            plan.setMaxProducts(tenant.getMaxProducts());
            plan.setMaxStaff(tenant.getMaxStaff());
            plan.setMaxStores(tenant.getMaxStores());
            plan.setMaxStorageMb(tenant.getMaxStorageMb());
            plan.setActive(true);
            return plans.save(plan);
        });
    }

    @Transactional
    public View upsert(String code, UpsertRequest request) {
        String normalized = normalize(code);
        if (!CODE.matcher(normalized).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PLAN_CODE", "套餐代码需为 2-48 位大写字母、数字、横线或下划线");
        }
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PLAN_NAME", "套餐名称不能为空");
        }
        ServicePlan plan = plans.findByCode(normalized).orElseGet(ServicePlan::new);
        plan.setCode(normalized);
        plan.setName(request.name().trim());
        plan.setDescription(trim(request.description(), 500));
        plan.setPriceCent(nonNegative(request.priceCent(), plan.getPriceCent()));
        plan.setBillingMonths(positive(request.billingMonths(), plan.getBillingMonths(), 1, 120));
        plan.setTrialDays(nonNegativeInt(request.trialDays(), plan.getTrialDays(), 0, 365));
        plan.setGraceDays(nonNegativeInt(request.graceDays(), plan.getGraceDays(), 0, 90));
        plan.setMaxMembers(positive(request.maxMembers(), plan.getMaxMembers(), 1, Integer.MAX_VALUE));
        plan.setMaxProducts(positive(request.maxProducts(), plan.getMaxProducts(), 1, Integer.MAX_VALUE));
        plan.setMaxStaff(positive(request.maxStaff(), plan.getMaxStaff(), 1, Integer.MAX_VALUE));
        plan.setMaxStores(positive(request.maxStores(), plan.getMaxStores(), 1, Integer.MAX_VALUE));
        plan.setMaxStorageMb(positive(request.maxStorageMb(), plan.getMaxStorageMb(), 1, Integer.MAX_VALUE));
        plan.setActive(request.active() == null ? plan.getActive() : request.active());
        return View.from(plans.save(plan));
    }

    private String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private long nonNegative(Long value, Long fallback) { return value == null ? fallback : Math.max(0, value); }

    private int nonNegativeInt(Integer value, Integer fallback, int min, int max) {
        return value == null ? fallback : Math.max(min, Math.min(max, value));
    }

    private int positive(Integer value, Integer fallback, int min, int max) {
        return value == null ? fallback : Math.max(min, Math.min(max, value));
    }

    private String trim(String value, int max) {
        return value == null || value.isBlank() ? null : value.trim().substring(0, Math.min(max, value.trim().length()));
    }

    public record UpsertRequest(String name, String description, Long priceCent, Integer billingMonths,
                                Integer trialDays, Integer graceDays, Integer maxMembers, Integer maxProducts,
                                Integer maxStaff, Integer maxStores, Integer maxStorageMb, Boolean active) { }

    public record View(Long id, String code, String name, String description, Long priceCent,
                       Integer billingMonths, Integer trialDays, Integer graceDays, Integer maxMembers,
                       Integer maxProducts, Integer maxStaff, Integer maxStores, Integer maxStorageMb,
                       Boolean active) {
        public static View from(ServicePlan plan) {
            return new View(plan.getId(), plan.getCode(), plan.getName(), plan.getDescription(), plan.getPriceCent(),
                    plan.getBillingMonths(), plan.getTrialDays(), plan.getGraceDays(), plan.getMaxMembers(),
                    plan.getMaxProducts(), plan.getMaxStaff(), plan.getMaxStores(), plan.getMaxStorageMb(),
                    plan.getActive());
        }
    }
}
