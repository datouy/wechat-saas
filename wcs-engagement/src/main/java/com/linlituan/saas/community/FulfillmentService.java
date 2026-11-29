package com.linlituan.saas.community;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.FulfillmentPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class FulfillmentService implements FulfillmentPort {
    private final PickupPointRepository pickupPoints;
    private final CommunityRepository communities;
    private final LeaderRepository leaders;
    private final MemberAddressRepository addresses;
    private final MemberRepository members;

    public FulfillmentService(PickupPointRepository pickupPoints, CommunityRepository communities,
                              LeaderRepository leaders, MemberAddressRepository addresses,
                              MemberRepository members) {
        this.pickupPoints = pickupPoints;
        this.communities = communities;
        this.leaders = leaders;
        this.addresses = addresses;
        this.members = members;
    }

    @Override
    public FulfillmentInfo resolve(Long tenantId, Long memberId, String deliveryType,
                                   Long pickupPointId, Long addressId) {
        members.findByIdAndTenantId(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会员不存在"));
        String type = deliveryType == null || deliveryType.isBlank() ? "PICKUP" : deliveryType.trim().toUpperCase();
        if ("PICKUP".equals(type)) {
            if (pickupPointId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "PICKUP_POINT_REQUIRED", "请选择自提点");
            }
            PickupPoint point = pickupPoints.findByIdAndTenantIdAndEnabledTrue(pickupPointId, tenantId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PICKUP_POINT_NOT_FOUND", "自提点不可用"));
            Community community = communities.findByIdAndTenantId(point.getCommunityId(), tenantId)
                    .filter(item -> Boolean.TRUE.equals(item.getEnabled()))
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "COMMUNITY_DISABLED", "社区已停用"));
            Long leaderId = leaders.findByTenantIdAndPickupPointIdAndStatus(tenantId, point.getId(), "ACTIVE")
                    .map(Leader::getId).orElse(null);
            String address = Stream.of(community.getName(), point.getAddress())
                    .filter(value -> value != null && !value.isBlank()).collect(Collectors.joining(" · "));
            return new FulfillmentInfo("PICKUP", point.getId(), point.getName(), address,
                    point.getContactName(), point.getContactPhone(), address, null, null, leaderId);
        }
        if ("HOME".equals(type)) {
            if (addressId == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ADDRESS_REQUIRED", "请选择收货地址");
            }
            MemberAddress address = addresses.findByIdAndTenantIdAndMemberId(addressId, tenantId, memberId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ADDRESS_NOT_FOUND", "收货地址不存在"));
            String full = Stream.of(address.getProvince(), address.getCity(), address.getDistrict(), address.getDetail())
                    .filter(value -> value != null && !value.isBlank()).collect(Collectors.joining(" "));
            return new FulfillmentInfo("HOME", null, null, null, address.getReceiverName(),
                    address.getPhone(), full, address.getProvince(), address.getCity(), null);
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "DELIVERY_TYPE", "配送方式无效");
    }
}
