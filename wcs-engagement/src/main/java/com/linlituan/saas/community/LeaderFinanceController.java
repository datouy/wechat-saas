package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class LeaderFinanceController {
    private final LeaderFinanceService service;

    public LeaderFinanceController(LeaderFinanceService service) { this.service = service; }

    @GetMapping("/api/member/leader-account")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<LeaderAccount> account() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.account(context.tenantId(), context.userId()));
    }

    @GetMapping("/api/member/leader-withdrawals")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<LeaderWithdrawal>> mine() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.mine(context.tenantId(), context.userId()));
    }

    @PostMapping("/api/member/leader-withdrawals")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<LeaderWithdrawal> request(@Valid @RequestBody LeaderFinanceService.WithdrawalRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.requestWithdrawal(context.tenantId(), context.userId(), request));
    }

    @GetMapping("/api/admin/leader-withdrawals")
    @PreAuthorize("hasRole('OWNER')")
    @RequirePermission("finance.manage")
    public ApiResponse<List<LeaderWithdrawal>> list(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "100") int size) {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId(), page, size));
    }

    @PostMapping("/api/admin/leader-withdrawals/{id}/review")
    @PreAuthorize("hasRole('OWNER')")
    @RequirePermission("finance.manage")
    public ApiResponse<LeaderWithdrawal> review(@PathVariable Long id,
                                                @Valid @RequestBody LeaderFinanceService.ReviewRequest request) {
        return ApiResponse.ok(service.review(TenantContext.require().tenantId(), id,
                request.approved(), request.note()));
    }

    @PostMapping("/api/admin/leader-withdrawals/{id}/paid")
    @PreAuthorize("hasRole('OWNER')")
    @RequirePermission("finance.manage")
    public ApiResponse<LeaderWithdrawal> paid(@PathVariable Long id) {
        return ApiResponse.ok(service.markPaid(TenantContext.require().tenantId(), id));
    }
}
