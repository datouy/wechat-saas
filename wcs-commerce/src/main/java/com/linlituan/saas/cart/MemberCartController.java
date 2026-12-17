package com.linlituan.saas.cart;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/member/cart")
@PreAuthorize("hasRole('MEMBER')")
public class MemberCartController {
    private final CartService service;

    public MemberCartController(CartService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<CartDtos.CartView>> list() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.list(context.tenantId(), context.userId()));
    }

    @PostMapping
    public ApiResponse<CartDtos.CartView> add(@Valid @RequestBody CartDtos.AddRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.add(context.tenantId(), context.userId(), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<CartDtos.CartView> update(@PathVariable Long id,
                                                 @Valid @RequestBody CartDtos.UpdateRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(service.update(context.tenantId(), context.userId(), id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> remove(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        service.remove(context.tenantId(), context.userId(), id);
        return ApiResponse.ok(null);
    }

    @DeleteMapping
    public ApiResponse<Void> clear() {
        TenantContext.Context context = TenantContext.require();
        service.clear(context.tenantId(), context.userId());
        return ApiResponse.ok(null);
    }
}
