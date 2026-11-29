package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.RequirePermission;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/finance/wechat-bill")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@RequirePermission("finance.manage")
public class WechatPaymentBillController {
    private final WechatPaymentBillService service;

    public WechatPaymentBillController(WechatPaymentBillService service) {
        this.service = service;
    }

    @PostMapping("/import")
    public ApiResponse<WechatPaymentBillService.BillSummary> importBill(@RequestParam String date) {
        return ApiResponse.ok(service.importBill(TenantContext.require().tenantId(), LocalDate.parse(date)));
    }

    @GetMapping("/summary")
    public ApiResponse<WechatPaymentBillService.BillSummary> summary(@RequestParam String date) {
        return ApiResponse.ok(service.summary(TenantContext.require().tenantId(), LocalDate.parse(date)));
    }
}
