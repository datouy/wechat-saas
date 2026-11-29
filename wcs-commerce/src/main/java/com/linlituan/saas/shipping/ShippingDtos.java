package com.linlituan.saas.shipping;

import java.time.Instant;
import java.util.List;

public final class ShippingDtos {
    private ShippingDtos() {
    }

    public record ZoneRequest(String provincePattern, String cityPattern,
                              Long feeCent, Long freeThresholdCent) {
    }

    public record TemplateRequest(String name, Long defaultFeeCent, Long freeThresholdCent,
                                  Boolean enabled, Boolean isDefault, List<ZoneRequest> zones) {
    }

    public record ZoneView(Long id, String provincePattern, String cityPattern,
                           Long feeCent, Long freeThresholdCent) {
    }

    public record View(Long id, String name, Long defaultFeeCent, Long freeThresholdCent,
                       Boolean enabled, Boolean isDefault, List<ZoneView> zones) {
    }

    public record Quote(Long templateId, String templateName, Long feeCent, String reason) {
    }

    public record WaybillRequest(String company, String prefillTrackingNo) {
    }

    public record WaybillView(Long id, Long orderId, String provider, String company,
                              String waybillNo, String status, Instant createdAt) {
    }
}
