package com.linlituan.saas.shipping;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.FulfillmentPort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ShippingService {
    private final ShippingTemplateRepository templates;
    private final ShippingZoneRepository zones;

    public ShippingService(ShippingTemplateRepository templates, ShippingZoneRepository zones) {
        this.templates = templates;
        this.zones = zones;
    }

    public ShippingDtos.Quote quote(Long tenantId, FulfillmentPort.FulfillmentInfo info, long goodsAmount) {
        if ("PICKUP".equals(info.deliveryType())) return new ShippingDtos.Quote(null, null, 0L, "自提免运费");
        ShippingTemplate template = templates.findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(tenantId)
                .orElse(null);
        if (template == null) return new ShippingDtos.Quote(null, null, 0L, "未配置运费模板");
        ShippingZone matched = zones.findByTenantIdAndTemplateIdOrderByIdAsc(tenantId, template.getId()).stream()
                .filter(zone -> matches(zone.getProvincePattern(), info.province())
                        && matches(zone.getCityPattern(), info.city()))
                .findFirst().orElse(null);
        Long threshold = matched == null ? template.getFreeThresholdCent()
                : (matched.getFreeThresholdCent() == null ? template.getFreeThresholdCent()
                : matched.getFreeThresholdCent());
        long baseFee = matched == null ? template.getDefaultFeeCent() : matched.getFeeCent();
        long fee = threshold != null && goodsAmount >= threshold ? 0L : baseFee;
        return new ShippingDtos.Quote(template.getId(), template.getName(), fee,
                fee == 0 ? "免运费" : (matched == null ? "默认运费" : "区域运费"));
    }

    public List<ShippingDtos.View> list(Long tenantId) {
        return templates.findByTenantIdOrderByIsDefaultDescCreatedAtAsc(tenantId).stream().map(this::view).toList();
    }

    @Transactional
    public ShippingDtos.View save(Long tenantId, Long id, ShippingDtos.TemplateRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请输入模板名称");
        }
        ShippingTemplate template = id == null ? new ShippingTemplate()
                : templates.findByIdAndTenantId(id, tenantId)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "运费模板不存在"));
        template.setTenantId(tenantId);
        template.setName(request.name().trim());
        template.setDefaultFeeCent(Math.max(0, request.defaultFeeCent() == null ? 0 : request.defaultFeeCent()));
        template.setFreeThresholdCent(nonNegative(request.freeThresholdCent()));
        template.setEnabled(request.enabled() == null || request.enabled());
        template.setIsDefault(Boolean.TRUE.equals(request.isDefault()));
        if (template.getIsDefault()) {
            templates.findByTenantIdOrderByIsDefaultDescCreatedAtAsc(tenantId).forEach(item -> {
                if (!item.getId().equals(template.getId()) && Boolean.TRUE.equals(item.getIsDefault())) {
                    item.setIsDefault(false);
                    templates.save(item);
                }
            });
        }
        templates.save(template);
        zones.deleteByTenantIdAndTemplateId(tenantId, template.getId());
        if (request.zones() != null) {
            for (ShippingDtos.ZoneRequest row : request.zones()) {
                ShippingZone zone = new ShippingZone();
                zone.setTenantId(tenantId);
                zone.setTemplateId(template.getId());
                zone.setProvincePattern(trim(row.provincePattern(), 80));
                zone.setCityPattern(trim(row.cityPattern(), 80));
                zone.setFeeCent(Math.max(0, row.feeCent() == null ? 0 : row.feeCent()));
                zone.setFreeThresholdCent(nonNegative(row.freeThresholdCent()));
                zones.save(zone);
            }
        }
        return view(template);
    }

    @Transactional
    public void delete(Long tenantId, Long id) {
        ShippingTemplate template = templates.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "运费模板不存在"));
        zones.deleteByTenantIdAndTemplateId(tenantId, id);
        templates.delete(template);
    }

    private ShippingDtos.View view(ShippingTemplate template) {
        List<ShippingDtos.ZoneView> rows = zones.findByTenantIdAndTemplateIdOrderByIdAsc(
                template.getTenantId(), template.getId()).stream().map(zone -> new ShippingDtos.ZoneView(
                        zone.getId(), zone.getProvincePattern(), zone.getCityPattern(), zone.getFeeCent(),
                        zone.getFreeThresholdCent())).toList();
        return new ShippingDtos.View(template.getId(), template.getName(), template.getDefaultFeeCent(),
                template.getFreeThresholdCent(), template.getEnabled(), template.getIsDefault(), rows);
    }

    private boolean matches(String pattern, String value) {
        if (pattern == null || pattern.isBlank()) return true;
        if (value == null) return false;
        return value.contains(pattern.trim()) || pattern.contains(value.trim());
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    private Long nonNegative(Long value) {
        return value == null ? null : Math.max(0, value);
    }
}
