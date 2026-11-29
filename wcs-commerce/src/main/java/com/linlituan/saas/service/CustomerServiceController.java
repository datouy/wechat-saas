package com.linlituan.saas.service;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
public class CustomerServiceController {
    private final CustomerService service;

    public CustomerServiceController(CustomerService service) {
        this.service = service;
    }

    @GetMapping("/api/member/service-conversation")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<CustomerService.ConversationView> mine() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.mine(context.tenantId(), context.userId()));
    }

    @PostMapping("/api/member/service-conversation/messages")
    @PreAuthorize("hasRole('MEMBER')")
    public ApiResponse<CustomerService.MessageView> send(@RequestBody CustomerService.SendRequest request) {
        TenantContext.Context context = TenantContext.require();
        CustomerService.ConversationView conversation = service.mine(context.tenantId(), context.userId());
        return ApiResponse.ok(service.send(context.tenantId(), conversation.id(), "MEMBER",
                context.userId(), request.content(), context.userId()));
    }

    @GetMapping("/api/admin/service-conversations")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<List<CustomerService.ConversationView>> list() {
        return ApiResponse.ok(service.list(TenantContext.require().tenantId()));
    }

    @PostMapping("/api/admin/service-conversations/{id}/messages")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER','FULFILLMENT')")
    public ApiResponse<CustomerService.MessageView> reply(@PathVariable Long id,
                                                          @RequestBody CustomerService.SendRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.send(context.tenantId(), id, "ADMIN",
                context.userId(), request.content(), null));
    }
}
