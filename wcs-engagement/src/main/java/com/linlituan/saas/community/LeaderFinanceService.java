package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class LeaderFinanceService {
    private final LeaderRepository leaders;
    private final LeaderAccountRepository accounts;
    private final LeaderWithdrawalRepository withdrawals;

    public LeaderFinanceService(LeaderRepository leaders, LeaderAccountRepository accounts,
                                LeaderWithdrawalRepository withdrawals) {
        this.leaders = leaders;
        this.accounts = accounts;
        this.withdrawals = withdrawals;
    }

    @Transactional
    public void addPending(Long tenantId, Long leaderId, long amount) {
        LeaderAccount account = accountForUpdate(tenantId, leaderId);
        account.setPendingCent(account.getPendingCent() + amount);
        accounts.save(account);
    }

    @Transactional
    public void settle(Long tenantId, Long leaderId, long amount) {
        LeaderAccount account = accountForUpdate(tenantId, leaderId);
        account.setPendingCent(Math.max(0, account.getPendingCent() - amount));
        account.setAvailableCent(account.getAvailableCent() + amount);
        accounts.save(account);
    }

    @Transactional
    public void reverseSettled(Long tenantId, Long leaderId, long amount) {
        LeaderAccount account = accountForUpdate(tenantId, leaderId);
        account.setAvailableCent(Math.max(0, account.getAvailableCent() - amount));
        accounts.save(account);
    }

    @Transactional
    public void reversePending(Long tenantId, Long leaderId, long amount) {
        LeaderAccount account = accountForUpdate(tenantId, leaderId);
        account.setPendingCent(Math.max(0, account.getPendingCent() - amount));
        accounts.save(account);
    }

    @Transactional
    public LeaderAccount account(Long tenantId, Long memberId) {
        Leader leader = leaderForMember(tenantId, memberId);
        return accountForUpdate(tenantId, leader.getId());
    }

    public List<LeaderWithdrawal> mine(Long tenantId, Long memberId) {
        return withdrawals.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId);
    }

    @Transactional
    public LeaderWithdrawal requestWithdrawal(Long tenantId, Long memberId, WithdrawalRequest request) {
        if (request == null || request.amountCent() == null || request.accountName() == null
                || request.accountName().isBlank() || request.accountNo() == null || request.accountNo().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WITHDRAWAL_REQUIRED", "请填写提现金额和收款账户");
        }
        Leader leader = leaderForMember(tenantId, memberId);
        LeaderAccount account = accountForUpdate(tenantId, leader.getId());
        long amount = request.amountCent();
        if (amount <= 0 || amount > account.getAvailableCent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WITHDRAW_AMOUNT", "可提现余额不足");
        }
        account.setAvailableCent(account.getAvailableCent() - amount);
        account.setFrozenCent(account.getFrozenCent() + amount);
        accounts.save(account);
        LeaderWithdrawal withdrawal = new LeaderWithdrawal();
        withdrawal.setTenantId(tenantId);
        withdrawal.setLeaderId(leader.getId());
        withdrawal.setMemberId(memberId);
        withdrawal.setAmountCent(amount);
        withdrawal.setAccountName(trim(request.accountName(), 160));
        withdrawal.setAccountNo(trim(request.accountNo(), 256));
        withdrawal.setBankName(trim(request.bankName(), 256));
        withdrawal.setStatus("REQUESTED");
        return withdrawals.save(withdrawal);
    }

    public List<LeaderWithdrawal> list(Long tenantId) { return list(tenantId, 0, 100); }

    public List<LeaderWithdrawal> list(Long tenantId, int page, int size) {
        return withdrawals.findByTenantIdOrderByCreatedAtDesc(tenantId,
                org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(200, Math.max(1, size))))
                .getContent();
    }

    @Transactional
    public LeaderWithdrawal review(Long tenantId, Long id, boolean approved, String note) {
        LeaderWithdrawal withdrawal = withdrawals.findForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WITHDRAWAL_NOT_FOUND", "提现申请不存在"));
        if (!"REQUESTED".equals(withdrawal.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "WITHDRAWAL_STATE", "提现申请已处理");
        }
        LeaderAccount account = accountForUpdate(tenantId, withdrawal.getLeaderId());
        if (approved) {
            withdrawal.setStatus("APPROVED");
        } else {
            withdrawal.setStatus("REJECTED");
            account.setFrozenCent(Math.max(0, account.getFrozenCent() - withdrawal.getAmountCent()));
            account.setAvailableCent(account.getAvailableCent() + withdrawal.getAmountCent());
            accounts.save(account);
        }
        withdrawal.setReviewNote(trim(note, 300));
        withdrawal.setReviewedBy(TenantContext.require().userId());
        withdrawal.setReviewedAt(Instant.now());
        return withdrawals.save(withdrawal);
    }

    @Transactional
    public LeaderWithdrawal markPaid(Long tenantId, Long id) {
        LeaderWithdrawal withdrawal = withdrawals.findForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WITHDRAWAL_NOT_FOUND", "提现申请不存在"));
        if (!"APPROVED".equals(withdrawal.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "WITHDRAWAL_STATE", "提现申请未审核通过");
        }
        LeaderAccount account = accountForUpdate(tenantId, withdrawal.getLeaderId());
        account.setFrozenCent(Math.max(0, account.getFrozenCent() - withdrawal.getAmountCent()));
        account.setWithdrawnCent(account.getWithdrawnCent() + withdrawal.getAmountCent());
        accounts.save(account);
        withdrawal.setStatus("PAID");
        withdrawal.setPaidAt(Instant.now());
        return withdrawals.save(withdrawal);
    }

    private LeaderAccount accountForUpdate(Long tenantId, Long leaderId) {
        leaders.findByIdAndTenantIdForUpdate(leaderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "LEADER_NOT_FOUND", "团长不存在"));
        return accounts.findForUpdate(tenantId, leaderId).orElseGet(() -> create(tenantId, leaderId));
    }

    private LeaderAccount create(Long tenantId, Long leaderId) {
        LeaderAccount account = new LeaderAccount();
        account.setTenantId(tenantId);
        account.setLeaderId(leaderId);
        return accounts.save(account);
    }

    private Leader leaderForMember(Long tenantId, Long memberId) {
        return leaders.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .filter(leader -> leader.getMemberId().equals(memberId) && "ACTIVE".equals(leader.getStatus()))
                .findFirst().orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "LEADER_NOT_FOUND", "当前会员不是团长"));
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String valueTrimmed = value.trim();
        return valueTrimmed.substring(0, Math.min(max, valueTrimmed.length()));
    }

    public record WithdrawalRequest(
            @jakarta.validation.constraints.NotNull(message = "请输入提现金额")
            @jakarta.validation.constraints.Positive(message = "提现金额必须大于 0") Long amountCent,
            @jakarta.validation.constraints.NotBlank(message = "请输入收款人姓名")
            @jakarta.validation.constraints.Size(max = 160, message = "收款人姓名过长") String accountName,
            @jakarta.validation.constraints.NotBlank(message = "请输入收款账号")
            @jakarta.validation.constraints.Size(max = 256, message = "收款账号过长") String accountNo,
            @jakarta.validation.constraints.Size(max = 256, message = "开户行名称过长") String bankName) { }
    public record ReviewRequest(boolean approved,
                                @jakarta.validation.constraints.Size(max = 300, message = "审核说明过长") String note) { }
}
