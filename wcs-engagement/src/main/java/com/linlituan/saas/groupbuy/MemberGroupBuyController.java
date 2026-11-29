package com.linlituan.saas.groupbuy;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/member/group-buys")
@PreAuthorize("hasRole('MEMBER')")
public class MemberGroupBuyController {
    private final GroupBuyService service;

    public MemberGroupBuyController(GroupBuyService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<GroupBuyDtos.View>> list(@RequestParam(required = false) String status) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.list(context.tenantId(), status, context.userId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<GroupBuyDtos.View> detail(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.get(context.tenantId(), id, context.userId()));
    }

    @PostMapping("/{id}/join")
    public ApiResponse<GroupBuyDtos.SessionView> join(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.startSession(context.tenantId(), id, context.userId()));
    }

    @PostMapping("/{id}/sessions")
    public ApiResponse<GroupBuyDtos.SessionView> start(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.startSession(context.tenantId(), id, context.userId()));
    }

    @PostMapping("/sessions/{sessionId}/join")
    public ApiResponse<GroupBuyDtos.SessionView> joinSession(@PathVariable Long sessionId) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.joinSession(context.tenantId(), sessionId, context.userId()));
    }

    @PostMapping("/invites/{inviteCode}/join")
    public ApiResponse<GroupBuyDtos.SessionView> joinByInvite(@PathVariable String inviteCode) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.joinByInvite(context.tenantId(), inviteCode, context.userId()));
    }
}

