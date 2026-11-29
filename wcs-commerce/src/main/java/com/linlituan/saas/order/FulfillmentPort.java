package com.linlituan.saas.order;

public interface FulfillmentPort {
    FulfillmentInfo resolve(Long tenantId, Long memberId, String deliveryType,
                            Long pickupPointId, Long addressId);

    record FulfillmentInfo(String deliveryType, Long pickupPointId, String pickupPointName,
                           String pickupAddress, String receiverName, String receiverPhone,
                           String deliveryAddress, String province, String city, Long leaderId) {
    }
}
