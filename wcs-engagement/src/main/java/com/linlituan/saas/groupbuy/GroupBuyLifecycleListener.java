package com.linlituan.saas.groupbuy;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderLifecycleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class GroupBuyLifecycleListener implements OrderLifecycleListener {
    private final GroupBuySessionRepository sessions;
    private final GroupBuySessionMemberRepository members;

    public GroupBuyLifecycleListener(GroupBuySessionRepository sessions,
                                     GroupBuySessionMemberRepository members) {
        this.sessions = sessions;
        this.members = members;
    }

    @Override
    @Transactional
    public void onPaid(Order order) {
        if (order.getGroupBuyId() == null) return;
        GroupBuySessionMember member = members.findForUpdateByOrderId(order.getTenantId(), order.getId()).orElse(null);
        if (member == null) return;
        member.setPaymentStatus("PAID");
        member.setPaidAt(Instant.now());
        members.save(member);
        GroupBuySession session = sessions.findForUpdate(order.getTenantId(), member.getSessionId()).orElse(null);
        if (session == null || !"OPEN".equals(session.getStatus())) return;
        long paid = members.countByTenantIdAndSessionIdAndPaymentStatus(
                order.getTenantId(), session.getId(), "PAID");
        if (paid >= session.getRequiredParticipants()) {
            session.setStatus("SUCCESS");
            session.setSuccessAt(Instant.now());
            sessions.save(session);
        }
    }

    @Override
    @Transactional
    public void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
        if (!fullRefund || order.getGroupBuyId() == null) return;
        GroupBuySessionMember member = members.findForUpdateByOrderId(order.getTenantId(), order.getId()).orElse(null);
        if (member == null) return;
        member.setPaymentStatus("REFUNDED");
        member.setRefundedAt(Instant.now());
        member.setOrderId(null);
        member.setOrderNo(null);
        members.save(member);
    }

    @Override
    @Transactional
    public void onCancelled(Order order) {
        if (order.getGroupBuyId() == null) return;
        GroupBuySessionMember member = members.findForUpdateByOrderId(order.getTenantId(), order.getId()).orElse(null);
        if (member == null || "PAID".equals(member.getPaymentStatus())) return;
        member.setPaymentStatus("CANCELLED");
        member.setOrderId(null);
        member.setOrderNo(null);
        members.save(member);
    }
}
