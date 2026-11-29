package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/member/payments")
@PreAuthorize("hasRole('MEMBER')")
public class MemberPaymentController {
    private final WechatPaymentService payments;

    public MemberPaymentController(WechatPaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/orders/{id}/pay")
    public ApiResponse<Map<String, Object>> pay(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(payments.pay(context.tenantId(), context.userId(), id));
    }

    @PostMapping("/orders/{id}/sync")
    public ApiResponse<Map<String, Object>> sync(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(payments.syncOrder(context.tenantId(), context.userId(), id));
    }
}
