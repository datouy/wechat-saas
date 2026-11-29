package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/member/discovery")
@PreAuthorize("hasRole('MEMBER')")
public class MemberDiscoveryController {
    private final ProductDiscoveryService discovery;

    public MemberDiscoveryController(ProductDiscoveryService discovery) {
        this.discovery = discovery;
    }

    @GetMapping("/hot")
    public ApiResponse<List<ProductDtos.ProductView>> hot(@RequestParam(defaultValue = "7") int days,
                                                         @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(discovery.hot(TenantContext.require().tenantId(), days, limit));
    }

    @GetMapping("/recommendations")
    public ApiResponse<List<ProductDtos.ProductView>> recommendations(
            @RequestParam(defaultValue = "10") int limit) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(discovery.recommendations(context.tenantId(), context.userId(), limit));
    }
}
