package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/member")
@PreAuthorize("hasRole('MEMBER')")
public class MemberFulfillmentController {
    private final CommunityService communities;
    private final MemberAddressService addresses;

    public MemberFulfillmentController(CommunityService communities, MemberAddressService addresses) {
        this.communities = communities;
        this.addresses = addresses;
    }

    @GetMapping("/pickup-points")
    public ApiResponse<List<CommunityDtos.PickupPointView>> pickupPoints() {
        return ApiResponse.ok(communities.pickupPoints(TenantContext.require().tenantId(), true));
    }

    @GetMapping("/addresses")
    public ApiResponse<List<CommunityDtos.AddressView>> addresses() {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(addresses.list(context.tenantId(), context.userId()));
    }

    @PostMapping("/addresses")
    public ApiResponse<CommunityDtos.AddressView> createAddress(@RequestBody CommunityDtos.AddressRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(addresses.create(context.tenantId(), context.userId(), request));
    }

    @PutMapping("/addresses/{id}")
    public ApiResponse<CommunityDtos.AddressView> updateAddress(
            @PathVariable Long id, @RequestBody CommunityDtos.AddressRequest request) {
        TenantContext.Context context = TenantContext.require();
        return ApiResponse.ok(addresses.update(context.tenantId(), context.userId(), id, request));
    }

    @DeleteMapping("/addresses/{id}")
    public ApiResponse<Void> deleteAddress(@PathVariable Long id) {
        TenantContext.Context context = TenantContext.require();
        addresses.delete(context.tenantId(), context.userId(), id);
        return ApiResponse.ok(null);
    }
}
