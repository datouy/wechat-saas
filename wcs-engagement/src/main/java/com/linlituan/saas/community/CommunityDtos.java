package com.linlituan.saas.community;

import java.time.Instant;
import java.time.LocalDate;

public final class CommunityDtos {
    private CommunityDtos() {
    }

    public record CommunityRequest(String name, String address, String contactName,
                                   String contactPhone, Boolean enabled) {
    }

    public record CommunityView(Long id, String name, String address, String contactName,
                                String contactPhone, Boolean enabled, Instant createdAt) {
        public static CommunityView from(Community item) {
            return new CommunityView(item.getId(), item.getName(), item.getAddress(), item.getContactName(),
                    item.getContactPhone(), item.getEnabled(), item.getCreatedAt());
        }
    }

    public record PickupPointRequest(Long communityId, String name, String address,
                                     String contactName, String contactPhone, Boolean enabled) {
    }

    public record PickupPointView(Long id, Long communityId, String communityName, String name,
                                  String address, String contactName, String contactPhone,
                                  Boolean enabled, Instant createdAt) {
    }

    public record LeaderRequest(Long memberId, Long pickupPointId, Integer commissionRateBps, String status) {
    }

    public record LeaderView(Long id, Long memberId, String memberName, Long pickupPointId,
                             String pickupPointName, Integer commissionRateBps, String status,
                             Instant createdAt) {
    }

    public record AddressRequest(String receiverName, String phone, String province, String city,
                                 String district, String detail, Boolean isDefault) {
    }

    public record AddressView(Long id, String receiverName, String phone, String province,
                              String city, String district, String detail, Boolean isDefault,
                              Instant createdAt) {
        public static AddressView from(MemberAddress item) {
            return new AddressView(item.getId(), item.getReceiverName(), item.getPhone(), item.getProvince(),
                    item.getCity(), item.getDistrict(), item.getDetail(), item.getIsDefault(), item.getCreatedAt());
        }
    }

    public record BatchRequest(Long pickupPointId, LocalDate batchDate, Instant cutoffAt,
                               String status, String note) {
    }

    public record BatchView(Long id, Long pickupPointId, String pickupPointName, LocalDate batchDate,
                            Instant cutoffAt, String status, String note, Instant createdAt) {
    }

    public record CommissionView(Long id, Long orderId, String orderNo, Long leaderId,
                                 Long pickupPointId, Long amountCent, String status,
                                 Instant settledAt, Instant createdAt) {
        public static CommissionView from(Commission item) {
            return new CommissionView(item.getId(), item.getOrderId(), item.getOrderNo(), item.getLeaderId(),
                    item.getPickupPointId(), item.getAmountCent(), item.getStatus(), item.getSettledAt(),
                    item.getCreatedAt());
        }
    }
}
