package com.linlituan.saas.tenant;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "false")
public class ServicePlanBootstrap implements ApplicationRunner {
    private final ServicePlanRepository plans;

    public ServicePlanBootstrap(ServicePlanRepository plans) {
        this.plans = plans;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensure("STANDARD", "标准版", "适合单店社区经营与日常团购", 9_900L,
                10_000, 2_000, 20, 1, 2_048, 14, 7);
        ensure("PROFESSIONAL", "专业版", "适合多门店、精细化会员运营与营销", 29_900L,
                50_000, 10_000, 80, 10, 10_240, 14, 7);
        ensure("ENTERPRISE", "企业版", "适合连锁品牌与大规模多租户运营", 99_900L,
                500_000, 100_000, 500, 100, 102_400, 30, 14);
    }

    private void ensure(String code, String name, String description, long priceCent,
                        int maxMembers, int maxProducts, int maxStaff, int maxStores,
                        int maxStorageMb, int trialDays, int graceDays) {
        if (plans.findByCode(code).isPresent()) return;
        ServicePlan plan = new ServicePlan();
        plan.setCode(code);
        plan.setName(name);
        plan.setDescription(description);
        plan.setPriceCent(priceCent);
        plan.setBillingMonths(1);
        plan.setTrialDays(trialDays);
        plan.setGraceDays(graceDays);
        plan.setMaxMembers(maxMembers);
        plan.setMaxProducts(maxProducts);
        plan.setMaxStaff(maxStaff);
        plan.setMaxStores(maxStores);
        plan.setMaxStorageMb(maxStorageMb);
        plan.setActive(true);
        plans.save(plan);
    }
}
