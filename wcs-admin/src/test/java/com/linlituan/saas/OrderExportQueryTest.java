package com.linlituan.saas;

import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderController;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.security.PermissionService;
import com.linlituan.saas.security.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OrderExportQueryTest {
    @Test
    void exportBatchesMembersAndNeutralizesSpreadsheetFormulas() {
        OrderRepository orders = mock(OrderRepository.class);
        MemberRepository members = mock(MemberRepository.class);
        PermissionService permissions = mock(PermissionService.class);
        OrderController controller = new OrderController(orders, mock(OrderItemRepository.class),
                mock(OrderRefundRepository.class), members, mock(OrderService.class), permissions);
        Order first = order(1L, 101L, "ORDER-1");
        Order second = order(2L, 102L, "ORDER-2");
        Order third = order(3L, 103L, "ORDER-3");
        when(permissions.currentStoreId(1L, 9L, "OWNER")).thenReturn(null);
        when(orders.findByTenantIdOrderByCreatedAtDesc(anyLong(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second, third)));
        Member formulaName = member(101L, "=SUM(1,2)");
        Member normalName = member(102L, "王五");
        Member blankName = member(103L, null);
        when(members.findByIdInAndTenantId(anyCollection(), eq(1L)))
                .thenReturn(List.of(formulaName, normalName, blankName));

        TenantContext.set(new TenantContext.Context(9L, 1L, "owner", "OWNER"));
        try {
            byte[] body = controller.exportCsv(null).getBody();
            String csv = new String(body, StandardCharsets.UTF_8);

            assertTrue(csv.contains("\"'=SUM(1,2)\""));
            assertTrue(csv.contains("\"王五\""));
            assertTrue(csv.contains("\"ORDER-3\",\"\""));
        } finally {
            TenantContext.clear();
        }

        verify(members).findByIdInAndTenantId(
                argThat(ids -> ids.containsAll(Set.of(101L, 102L, 103L))), eq(1L));
        verify(members, never()).findById(anyLong());
    }

    private Order order(Long id, Long memberId, String orderNo) {
        Order order = new Order();
        order.setId(id);
        order.setTenantId(1L);
        order.setMemberId(memberId);
        order.setOrderNo(orderNo);
        order.setStatus("PAID");
        order.setPaymentMode("MOCK");
        order.setGoodsAmountCent(100L);
        order.setPayAmountCent(100L);
        order.setCreatedAt(Instant.parse("2026-12-08T00:00:00Z"));
        return order;
    }

    private Member member(Long id, String nickname) {
        Member member = new Member();
        member.setId(id);
        member.setNickname(nickname);
        return member;
    }
}
