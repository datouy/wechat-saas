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
    public ApiResponse<WechatPaymentBillService.BillSummary> importBill(
            @RequestParam String date,
            @RequestParam(value = "file", required = false) org.springframework.web.multipart.MultipartFile file) {
        String csv = null;
        if (file != null && !file.isEmpty()) {
            if (file.getSize() > 20 * 1024 * 1024L) {
                throw new com.linlituan.saas.common.ApiException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "BILL_TOO_LARGE", "账单文件不能超过 20 MB");
            }
            try {
                byte[] bytes = file.getBytes();
                String content = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
                if (!content.contains("商户订单号") && bytes.length > 0 && (bytes[0] & 0xff) != 0x1f) {
                    content = new String(bytes, java.nio.charset.Charset.forName("GB18030"));
                }
                csv = content;
            } catch (java.io.IOException ex) {
                throw new com.linlituan.saas.common.ApiException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "BILL_READ_ERROR", "账单文件读取失败");
            }
        }
        return ApiResponse.ok(service.importBill(TenantContext.require().tenantId(), LocalDate.parse(date), csv));
    }

    @GetMapping("/summary")
    public ApiResponse<WechatPaymentBillService.BillSummary> summary(@RequestParam String date) {
        return ApiResponse.ok(service.summary(TenantContext.require().tenantId(), LocalDate.parse(date)));
    }
}
