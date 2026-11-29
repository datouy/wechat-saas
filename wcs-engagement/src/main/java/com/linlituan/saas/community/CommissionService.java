package com.linlituan.saas.community;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderLifecycleListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class CommissionService implements OrderLifecycleListener {
    private final CommissionRepository commissions;
    private final LeaderRepository leaders;
    private final AuditService audit;
    private final LeaderFinanceService finance;

    public CommissionService(CommissionRepository commissions, LeaderRepository leaders, AuditService audit,
                             LeaderFinanceService finance) {
        this.commissions = commissions;
        this.leaders = leaders;
        this.audit = audit;
        this.finance = finance;
    }

    @Override
    public void onPaid(Order order) {
        if (order.getLeaderId() == null || commissions.findByTenantIdAndOrderId(order.getTenantId(), order.getId()).isPresent()) {
            return;
        }
        Leader leader = leaders.findByIdAndTenantId(order.getLeaderId(), order.getTenantId())
                .filter(item -> "ACTIVE".equals(item.getStatus()))
                .filter(item -> item.getPickupPointId().equals(order.getPickupPointId()))
                .orElse(null);
        if (leader == null || leader.getCommissionRateBps() <= 0) return;
        Commission commission = new Commission();
        commission.setTenantId(order.getTenantId());
        commission.setOrderId(order.getId());
        commission.setOrderNo(order.getOrderNo());
        commission.setLeaderId(leader.getId());
        commission.setPickupPointId(leader.getPickupPointId());
        commission.setAmountCent(order.getPayAmountCent() * leader.getCommissionRateBps() / 10000);
        commission.setStatus("PENDING");
        commissions.save(commission);
        finance.addPending(order.getTenantId(), leader.getId(), commission.getAmountCent());
        audit.recordAsSystem(order.getTenantId(), "commission.create", "commission",
                String.valueOf(commission.getId()), Map.of("orderNo", order.getOrderNo(),
                        "amountCent", commission.getAmountCent()));
    }

    @Override
    public void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
        if (!fullRefund) return;
        commissions.findByTenantIdAndOrderId(order.getTenantId(), order.getId()).ifPresent(commission -> {
            boolean wasSettled = "SETTLED".equals(commission.getStatus());
            commission.setStatus(wasSettled ? "REFUND_AFTER_SETTLEMENT" : "CANCELLED");
            commissions.save(commission);
            if (wasSettled) {
                finance.reverseSettled(order.getTenantId(), commission.getLeaderId(), commission.getAmountCent());
            } else {
                finance.reversePending(order.getTenantId(), commission.getLeaderId(), commission.getAmountCent());
            }
            audit.recordAsSystem(order.getTenantId(), "commission.cancel", "commission",
                    String.valueOf(commission.getId()), Map.of("orderNo", order.getOrderNo()));
        });
    }

    public List<CommunityDtos.CommissionView> list(Long tenantId) {
        return commissions.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(CommunityDtos.CommissionView::from).toList();
    }

    @Transactional
    public CommunityDtos.CommissionView settle(Long tenantId, Long id) {
        Commission commission = commissions.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "佣金记录不存在"));
        if (!"PENDING".equals(commission.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "COMMISSION_STATE", "当前佣金状态不可结算");
        }
        commission.setStatus("SETTLED");
        commission.setSettledAt(Instant.now());
        commissions.save(commission);
        finance.settle(tenantId, commission.getLeaderId(), commission.getAmountCent());
        audit.record("commission.settle", "commission", String.valueOf(id),
                Map.of("amountCent", commission.getAmountCent()));
        return CommunityDtos.CommissionView.from(commission);
    }
}
