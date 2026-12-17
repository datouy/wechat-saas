package com.linlituan.saas;

import com.linlituan.saas.dashboard.DashboardController;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DashboardMemberNameTest {
    private final OrderRepository orders = mock(OrderRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final DashboardController controller = new DashboardController(orders, members, products);

    @AfterEach
    void clearTenantContext() {
        TenantContext.clear();
    }

    @Test
    void nullNicknameFallsBackInsteadOfBreakingDashboard() {
        Long tenantId = 1L;
        TenantContext.set(new TenantContext.Context(9L, tenantId, "admin", "OWNER"));

        Order order = new Order();
        order.setId(10L);
        order.setTenantId(tenantId);
        order.setMemberId(20L);
        order.setStatus("PENDING");
        order.setPayAmountCent(100L);
        order.setCreatedAt(Instant.now());
        when(orders.findByTenantIdOrderByCreatedAtDesc(eq(tenantId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(order)));

        Member member = new Member();
        member.setId(20L);
        member.setTenantId(tenantId);
        member.setNickname(null);
        when(members.findByIdInAndTenantId(anyCollection(), eq(tenantId))).thenReturn(List.of(member));

        var response = assertDoesNotThrow(() -> controller.dashboard());
        assertEquals("未知会员", response.data().recentOrders().getFirst().memberName());
    }
}
