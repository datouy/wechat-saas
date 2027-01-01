package com.linlituan.saas.wechat;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.NotificationRequested;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
public class NotificationCenterController {
    private final NotificationCenterService service;
    private final AuditService audit;

    public NotificationCenterController(NotificationCenterService service, AuditService audit) {
        this.service = service;
        this.audit = audit;
    }

    @GetMapping("/api/member/notifications")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<List<NotificationCenterService.NotificationView>> mine() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.mine(context.tenantId(), context.userId()));
    }

    @GetMapping("/api/member/notifications/unread-count")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<Map<String, Long>> unread() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(Map.of("count", service.unread(context.tenantId(), context.userId())));
    }

    @PostMapping("/api/member/notifications/{id}/read")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<NotificationCenterService.NotificationView> read(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.read(context.tenantId(), context.userId(), id));
    }

    @PostMapping("/api/member/notifications/read-all")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<Void> readAll() {
        TenantContext.Context context = TenantContext.require();
        service.readAll(context.tenantId(), context.userId());
        return ApiResponse.ok(null);
    }

    @GetMapping("/api/admin/notifications")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission({"marketing.manage", "wechat.manage"})
    public ApiResponse<List<NotificationCenterService.NotificationView>> adminList() {
        return ApiResponse.ok(service.adminList(TenantContext.require().tenantId()));
    }

    @GetMapping("/api/admin/notifications/deliveries")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission({"marketing.manage", "wechat.manage"})
    public ApiResponse<List<NotificationCenterService.DeliveryView>> deliveries() {
        return ApiResponse.ok(service.deliveries(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/notifications/send")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @com.linlituan.saas.common.RequirePermission({"marketing.manage", "wechat.manage"})
    public ApiResponse<Integer> send(@RequestBody NotificationCenterService.SendRequest request) {
        if (request == null || request.memberIds() == null || request.memberIds().isEmpty()) {
            return ApiResponse.ok(0);
        }
        Long tenantId = TenantContext.require().tenantId();
        int sent = 0;
        for (Long memberId : request.memberIds()) {
            service.send(new NotificationRequested(tenantId, memberId, request.eventCode(),
                    request.title(), request.content(), request.pagePath(), request.channels(),
                    Boolean.TRUE.equals(request.marketing())));
            sent++;
        }
        audit.record("notification.manual.send", "member", request.memberIds().toString(),
                Map.of("eventCode", request.eventCode() == null ? "system" : request.eventCode(),
                        "channels", request.channels() == null ? List.of("IN_APP") : request.channels(),
                        "marketing", Boolean.TRUE.equals(request.marketing()), "recipientCount", sent));
        return ApiResponse.ok(sent);
    }
}
