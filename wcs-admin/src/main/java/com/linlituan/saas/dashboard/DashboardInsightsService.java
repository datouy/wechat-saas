package com.linlituan.saas.dashboard;

import com.linlituan.saas.aftersale.AfterSaleRepository;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.community.LeaderWithdrawalRepository;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.coupon.CouponTemplateRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.product.ProductCategoryRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.service.ServiceConversationRepository;
import com.linlituan.saas.shipping.ShippingTemplateRepository;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
import com.linlituan.saas.wechat.NotificationDeliveryRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Builds the role-aware "what should I do next" panel. Counts are scoped to
 * the operator's store where an order relationship exists, and tasks the user
 * cannot open are omitted before any data leaves the server.
 */
@Service
public class DashboardInsightsService {
    private final PermissionService permissions;
    private final UserAccountRepository users;
    private final OrderRepository orders;
    private final ProductRepository products;
    private final ProductCategoryRepository categories;
    private final AfterSaleRepository afterSales;
    private final ServiceConversationRepository conversations;
    private final NotificationDeliveryRepository deliveries;
    private final LeaderWithdrawalRepository withdrawals;
    private final CouponTemplateRepository coupons;
    private final PickupPointRepository pickupPoints;
    private final ShippingTemplateRepository shippingTemplates;
    private final TenantWechatConfigRepository wechatConfigs;

    public DashboardInsightsService(PermissionService permissions, UserAccountRepository users,
                                    OrderRepository orders, ProductRepository products,
                                    ProductCategoryRepository categories, AfterSaleRepository afterSales,
                                    ServiceConversationRepository conversations,
                                    NotificationDeliveryRepository deliveries,
                                    LeaderWithdrawalRepository withdrawals, CouponTemplateRepository coupons,
                                    PickupPointRepository pickupPoints, ShippingTemplateRepository shippingTemplates,
                                    TenantWechatConfigRepository wechatConfigs) {
        this.permissions = permissions;
        this.users = users;
        this.orders = orders;
        this.products = products;
        this.categories = categories;
        this.afterSales = afterSales;
        this.conversations = conversations;
        this.deliveries = deliveries;
        this.withdrawals = withdrawals;
        this.coupons = coupons;
        this.pickupPoints = pickupPoints;
        this.shippingTemplates = shippingTemplates;
        this.wechatConfigs = wechatConfigs;
    }

    public Insights snapshot(Long tenantId, Long storeId, Long userId, String role) {
        Set<String> granted = granted(tenantId, userId, role);
        List<TodoItem> todos = new ArrayList<>();

        long paidOrders = storeId == null
                ? orders.countByTenantIdAndStatus(tenantId, "PAID")
                : orders.countByTenantIdAndStoreIdAndStatus(tenantId, storeId, "PAID");
        if (paidOrders > 0 && any(granted, "order.manage", "order.fulfill")) {
            todos.add(new TodoItem("paid-orders", "处理待履约订单", "客户已付款，及时发货或准备自提可以提高复购。",
                    paidOrders, "去处理", "/orders?status=PAID", "attention"));
        }

        long pendingAfterSales = afterSales.countForScope(tenantId, storeId, "PENDING");
        if (pendingAfterSales > 0 && has(granted, "order.manage")) {
            todos.add(new TodoItem("after-sales", "有售后申请待处理", "尽快给出处理结论，避免超过服务时效。",
                    pendingAfterSales, "查看售后", "/operations?tab=after-sales", "urgent"));
        }

        if (storeId == null) {
            long openConversations = conversations.countByTenantIdAndStatus(tenantId, "OPEN");
            if (openConversations > 0 && has(granted, "order.manage")) {
                todos.add(new TodoItem("service", "有顾客消息待回复", "及时回复在线咨询，减少流失和重复追问。",
                        openConversations, "去回复", "/operations?tab=service", "urgent"));
            }
        }

        long lowStock = products.countByTenantIdAndOnSaleTrueAndStockLessThanEqual(tenantId, 10);
        if (lowStock > 0 && has(granted, "product.manage")) {
            todos.add(new TodoItem("low-stock", "在售商品库存偏低", "库存不高于 10 的在售商品，建议尽快补货。",
                    lowStock, "查看商品", "/products?lowStock=true", "attention"));
        }

        long failedDeliveries = deliveries.countByTenantIdAndStatus(tenantId, "FAILED");
        if (failedDeliveries > 0 && has(granted, "marketing.manage")) {
            todos.add(new TodoItem("failed-deliveries", "消息发送失败", "检查短信或微信订阅消息配置，避免顾客漏收通知。",
                    failedDeliveries, "查看投递", "/notifications", "urgent"));
        }

        if ("OWNER".equals(role) && has(granted, "finance.manage")) {
            long pendingWithdrawals = withdrawals.countByTenantIdAndStatus(tenantId, "REQUESTED");
            if (pendingWithdrawals > 0) {
                todos.add(new TodoItem("withdrawals", "团长提现待审核", "核对提现申请后及时处理，保障团长体验。",
                        pendingWithdrawals, "审核提现", "/finance", "urgent"));
            }
        }

        List<OnboardingTask> onboarding = onboarding(tenantId, role, granted);
        return new Insights(List.copyOf(todos), List.copyOf(onboarding));
    }

    private List<OnboardingTask> onboarding(Long tenantId, String role, Set<String> granted) {
        List<OnboardingTask> tasks = new ArrayList<>();
        // Store pickup point is the primary fulfilment mode in community group buying.
        // Only mark fulfilment ready when customers can actually choose a pickup point or home shipping.
        if (has(granted, "community.manage") || has(granted, "order.manage") || has(granted, "store.manage")) {
            boolean hasPickup = pickupPoints.countByTenantIdAndEnabledTrue(tenantId) > 0;
            boolean hasShipping = shippingTemplates.countByTenantIdAndEnabledTrue(tenantId) > 0;
            String route = has(granted, "community.manage") ? "/operations?tab=pickup" : "/operations?tab=shipping";
            String detail = hasPickup
                    ? (hasShipping ? "顾客可选社区自提，也可送货上门。" : "顾客可正常选择社区自提点（自提免运费）。")
                    : (hasShipping ? "已开通送货上门；若主营社区自提，请继续添加自提点。" : "先建一个自提点，顾客下单时才能选“自提”。");
            tasks.add(new OnboardingTask("fulfillment", "配置自提点或配送",
                    detail,
                    route, hasPickup ? "查看自提点" : "去建自提点", hasPickup || hasShipping));
        }
        if (has(granted, "product.manage")) {
            tasks.add(new OnboardingTask("categories", "建立商品分类", "先搭好分类，顾客更容易找到商品。",
                    "/categories", "去分类", categories.countByTenantIdAndEnabledTrue(tenantId) > 0));
            tasks.add(new OnboardingTask("products", "上架首个商品", "完善价格、库存和图片后即可开始销售。",
                    "/products", "去上架", products.countByTenantIdAndOnSaleTrue(tenantId) > 0));
        }
        if (has(granted, "marketing.manage")) {
            tasks.add(new OnboardingTask("coupon", "准备首个优惠券", "用新客券或复购券完成第一次营销触达。",
                    "/coupons", "去创建", coupons.countByTenantId(tenantId) > 0));
        }
        if (has(granted, "wechat.manage")) {
            boolean configured = wechatConfigs.findByTenantId(tenantId).map(config -> {
                boolean payReady = Boolean.TRUE.equals(config.getPaymentEnabled())
                        && !Boolean.TRUE.equals(config.getMock())
                        && config.getAppId() != null && !config.getAppId().isBlank()
                        && config.getMchId() != null && !config.getMchId().isBlank()
                        && config.getApiV3KeyCipher() != null && !config.getApiV3KeyCipher().isBlank()
                        && config.getPrivateKeyCipher() != null && !config.getPrivateKeyCipher().isBlank()
                        && config.getNotifyUrl() != null && config.getNotifyUrl().startsWith("https://");
                boolean loginOnly = Boolean.FALSE.equals(config.getMock())
                        && config.getAppId() != null && !config.getAppId().isBlank()
                        && config.getAppSecretCipher() != null && !config.getAppSecretCipher().isBlank();
                return payReady || loginOnly;
            }).orElse(false);
            tasks.add(new OnboardingTask("wechat", "接入微信登录与收款",
                    configured ? "微信能力已配置。" : "填写 AppID/密钥并通过配置自检，或用平台收款前完成真实支付联调。",
                    "/wechat", configured ? "查看配置" : "去配置并自检", configured));
        }
        if ("OWNER".equals(role) && has(granted, "staff.manage")) {
            long staff = users.countByTenantIdAndRoleIn(tenantId, Set.of("OWNER", "MANAGER", "FULFILLMENT"));
            tasks.add(new OnboardingTask("staff", "邀请团队成员", "为运营或履约人员创建账号，并按职责分配权限。",
                    "/users", "去邀请", staff > 1));
        }
        tasks.add(new OnboardingTask("first-order", "完成首笔订单", "走通浏览、下单、支付和履约的完整链路。",
                "/orders?status=PAID", "查看已付订单", orders.countByTenantIdAndPaidAtIsNotNull(tenantId) > 0));
        return tasks;
    }

    private Set<String> granted(Long tenantId, Long userId, String role) {
        if ("OWNER".equals(role)) return Set.copyOf(PermissionService.CATALOG.keySet());
        return users.findByIdAndTenantId(userId, tenantId)
                .map(permissions::permissions)
                .map(LinkedHashSet::new)
                .map(Set::copyOf)
                .orElse(Set.of());
    }

    private boolean has(Set<String> granted, String permission) {
        return granted.contains(permission);
    }

    private boolean any(Set<String> granted, String... required) {
        for (String permission : required) if (granted.contains(permission)) return true;
        return false;
    }

    public record Insights(List<TodoItem> todos, List<OnboardingTask> onboarding) { }
    public record TodoItem(String key, String title, String detail, long count, String action,
                           String route, String tone) { }
    public record OnboardingTask(String key, String title, String detail, String route,
                                 String action, boolean completed) { }
}
