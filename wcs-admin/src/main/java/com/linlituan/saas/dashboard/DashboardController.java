package com.linlituan.saas.dashboard;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.security.TenantContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/dashboard")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("dashboard.view")
public class DashboardController {
    private final OrderRepository orders;
    private final MemberRepository members;
    private final ProductRepository products;
    private final PermissionService permissions;
    private final DashboardInsightsService insights;

    public DashboardController(OrderRepository orders, MemberRepository members, ProductRepository products,
                               PermissionService permissions, DashboardInsightsService insights) {
        this.orders = orders;
        this.members = members;
        this.products = products;
        this.permissions = permissions;
        this.insights = insights;
    }

    @GetMapping
    public ApiResponse<DashboardView> dashboard() {
        TenantContext.Context context = TenantContext.require();
        Long tenantId = context.tenantId();
        Long storeId = permissions.currentStoreId(tenantId, context.userId(), context.role());
        Instant startOfDay = LocalDate.now(ZoneId.of("Asia/Shanghai"))
                .atStartOfDay(ZoneId.of("Asia/Shanghai")).toInstant();

        List<Order> recentOrders = storeId == null
                ? orders.findByTenantIdOrderByCreatedAtDesc(tenantId, PageRequest.of(0, 6)).getContent()
                : orders.findByTenantIdAndStoreIdOrderByCreatedAtDesc(tenantId, storeId, PageRequest.of(0, 6)).getContent();
        Map<Long, String> memberNames = recentOrders.isEmpty() ? Map.of()
                : members.findByIdInAndTenantId(
                        recentOrders.stream().map(Order::getMemberId).collect(Collectors.toSet()), tenantId).stream()
                .collect(Collectors.toMap(Member::getId,
                        member -> member.getNickname() == null ? "未知会员" : member.getNickname()));
        List<OrderRow> recent = recentOrders.stream()
                .map(order -> toRow(order, memberNames.getOrDefault(order.getMemberId(), "未知会员"))).toList();

        long todayOrders = storeId == null
                ? orders.countByTenantIdAndCreatedAtAfter(tenantId, startOfDay)
                : orders.countByTenantIdAndStoreIdAndCreatedAtAfter(tenantId, storeId, startOfDay);
        long todayAmount = storeId == null
                ? orders.sumPaidSince(tenantId, startOfDay)
                : orders.sumPaidSinceForStore(tenantId, storeId, startOfDay);
        long pendingOrders = storeId == null
                ? orders.countByTenantIdAndStatus(tenantId, "PENDING")
                : orders.countByTenantIdAndStoreIdAndStatus(tenantId, storeId, "PENDING");
        DashboardInsightsService.Insights workbench = insights.snapshot(
                tenantId, storeId, context.userId(), context.role());
        return ApiResponse.ok(new DashboardView(
                todayOrders, todayAmount, pendingOrders,
                members.countByTenantId(tenantId), products.countByTenantId(tenantId),
                recent, workbench.todos(), workbench.onboarding()
        ));
    }

    private OrderRow toRow(Order order, String memberName) {
        return new OrderRow(order.getId(), order.getOrderNo(), order.getStatus(),
                order.getPayAmountCent(), memberName, order.getCreatedAt());
    }

    public record DashboardView(long todayOrders, long todayAmountCent, long pendingOrders,
                                long memberCount, long productCount, List<OrderRow> recentOrders,
                                List<DashboardInsightsService.TodoItem> todos,
                                List<DashboardInsightsService.OnboardingTask> onboarding) {
    }

    public record OrderRow(Long id, String orderNo, String status, Long payAmountCent,
                           String memberName, Instant createdAt) {
    }
}
