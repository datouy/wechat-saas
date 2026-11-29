package com.linlituan.saas.shipping;

import java.time.Instant;
import java.util.List;

public interface LogisticsProviderPort {
    String provider();
    List<ProviderTrack> query(String company, String trackingNo, String phone);
    WaybillResult createWaybill(WaybillRequest request);

    record ProviderTrack(Instant nodeTime, String description, String status) {
    }

    record WaybillRequest(String company, String trackingNo, String senderName, String senderPhone,
                          String senderAddress, String receiverName, String receiverPhone,
                          String receiverAddress, String goodsName, Integer quantity, String remark) {
    }

    record WaybillResult(String company, String waybillNo, String provider, String responseJson) {
    }
}
