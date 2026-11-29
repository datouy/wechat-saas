package com.linlituan.saas.membership;

import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.member.PointsLedgerEntry;
import com.linlituan.saas.member.PointsLedgerRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderLifecycleListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MemberLevelService implements OrderLifecycleListener {
    private final MemberLevelRepository levels;
    private final MemberRepository members;
    private final PointsLedgerRepository ledger;

    public MemberLevelService(MemberLevelRepository levels, MemberRepository members,
                              PointsLedgerRepository ledger) {
        this.levels = levels;
        this.members = members;
        this.ledger = ledger;
    }

    public CheckoutBenefits checkoutBenefits(Long tenantId, Long memberId) {
        Member member = members.findByIdAndTenantId(memberId, tenantId).orElse(null);
        if (member == null || member.getLevelId() == null) return CheckoutBenefits.NONE;
        MemberLevel level = levels.findByIdAndTenantId(member.getLevelId(), tenantId)
                .filter(MemberLevel::getEnabled).orElse(null);
        if (level == null) return CheckoutBenefits.NONE;
        return new CheckoutBenefits(level.getId(), level.getName(), level.getDiscountBps(),
                Boolean.TRUE.equals(level.getFreeShipping()));
    }

    @Override
    @Transactional
    public void onPaid(Order order) {
        Member member = members.findByIdAndTenantId(order.getTenantId(), order.getMemberId()).orElse(null);
        if (member == null) return;
        member.setGrowth(member.getGrowth() + Math.max(0, order.getPayAmountCent() / 100));
        List<MemberLevel> candidates = levels.findByTenantIdAndEnabledTrueOrderByMinSpentCentAscMinOrdersAsc(
                order.getTenantId());
        MemberLevel target = candidates.stream()
                .filter(level -> member.getTotalSpentCent() >= level.getMinSpentCent()
                        && member.getOrderCount() >= level.getMinOrders())
                .reduce((first, second) -> second).orElse(null);
        if (target != null) member.setLevelId(target.getId());
        long basePoints = order.getPayAmountCent() / 100;
        if (target != null && target.getPointsMultiplierBps() > 10000 && basePoints > 0) {
            long bonus = basePoints * target.getPointsMultiplierBps() / 10000 - basePoints;
            if (bonus > 0) {
                member.setPoints(member.getPoints() + bonus);
                PointsLedgerEntry entry = new PointsLedgerEntry();
                entry.setTenantId(order.getTenantId());
                entry.setMemberId(member.getId());
                entry.setChangeAmount(bonus);
                entry.setReason("会员等级积分加成：" + target.getName());
                entry.setRefId(order.getOrderNo());
                ledger.save(entry);
            }
        }
        members.save(member);
    }

    public record CheckoutBenefits(Long levelId, String levelName, Integer discountBps,
                                   boolean freeShipping) {
        public static final CheckoutBenefits NONE = new CheckoutBenefits(null, null, 10000, false);

        public long discounted(long amountCent) {
            if (amountCent <= 0) return 0;
            int bps = discountBps == null ? 10000 : Math.min(10000, Math.max(1, discountBps));
            return Math.max(1, Math.round(amountCent * bps / 10000.0));
        }
    }
}
