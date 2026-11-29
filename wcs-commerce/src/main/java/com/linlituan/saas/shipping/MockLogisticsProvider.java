package com.linlituan.saas.shipping;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "app.logistics.provider", havingValue = "mock", matchIfMissing = true)
class MockLogisticsProvider implements LogisticsProviderPort {
    @Override
    public String provider() {
        return "mock";
    }

    @Override
    public List<ProviderTrack> query(String company, String trackingNo, String phone) {
        return List.of(new ProviderTrack(Instant.now(), "测试物流轨迹：运输中", "IN_TRANSIT"));
    }

    @Override
    public WaybillResult createWaybill(WaybillRequest request) {
        String no = request.trackingNo() == null || request.trackingNo().isBlank()
                ? "MOCK" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase()
                : request.trackingNo();
        return new WaybillResult(request.company(), no, provider(), "{\"mock\":true}");
    }
}
