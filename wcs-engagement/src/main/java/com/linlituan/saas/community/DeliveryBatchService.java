package com.linlituan.saas.community;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DeliveryBatchService {
    private final DeliveryBatchRepository batches;
    private final PickupPointRepository pickupPoints;
    private final AuditService audit;

    public DeliveryBatchService(DeliveryBatchRepository batches, PickupPointRepository pickupPoints,
                                AuditService audit) {
        this.batches = batches;
        this.pickupPoints = pickupPoints;
        this.audit = audit;
    }

    public List<CommunityDtos.BatchView> list(Long tenantId) {
        Map<Long, PickupPoint> pointMap = pickupPoints.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .collect(Collectors.toMap(PickupPoint::getId, Function.identity()));
        return batches.findByTenantIdOrderByBatchDateDescCreatedAtDesc(tenantId).stream().map(item -> {
            PickupPoint point = pointMap.get(item.getPickupPointId());
            return toView(item, point == null ? "" : point.getName());
        }).toList();
    }

    @Transactional
    public CommunityDtos.BatchView create(Long tenantId, CommunityDtos.BatchRequest request) {
        PickupPoint point = pickupPoints.findByIdAndTenantId(request.pickupPointId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PICKUP_POINT_NOT_FOUND", "自提点不存在"));
        if (request.batchDate() == null || request.cutoffAt() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "配送日期和截单时间不能为空");
        }
        DeliveryBatch batch = new DeliveryBatch();
        batch.setTenantId(tenantId);
        batch.setPickupPointId(point.getId());
        batch.setBatchDate(request.batchDate());
        batch.setCutoffAt(request.cutoffAt());
        batch.setStatus(normalizeStatus(request.status()));
        batch.setNote(trim(request.note(), 200));
        batches.save(batch);
        audit.record("delivery-batch.create", "delivery-batch", String.valueOf(batch.getId()),
                Map.of("pickupPointId", point.getId(), "batchDate", batch.getBatchDate().toString()));
        return toView(batch, point.getName());
    }

    @Transactional
    public CommunityDtos.BatchView update(Long tenantId, Long id, CommunityDtos.BatchRequest request) {
        DeliveryBatch batch = batches.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "配送批次不存在"));
        PickupPoint point = pickupPoints.findByIdAndTenantId(request.pickupPointId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PICKUP_POINT_NOT_FOUND", "自提点不存在"));
        batch.setPickupPointId(point.getId());
        batch.setBatchDate(request.batchDate());
        batch.setCutoffAt(request.cutoffAt());
        batch.setStatus(normalizeStatus(request.status()));
        batch.setNote(trim(request.note(), 200));
        batches.save(batch);
        audit.record("delivery-batch.update", "delivery-batch", String.valueOf(id),
                Map.of("status", batch.getStatus()));
        return toView(batch, point.getName());
    }

    private String normalizeStatus(String status) {
        String value = status == null || status.isBlank() ? "OPEN" : status.toUpperCase();
        if (!java.util.Set.of("OPEN", "CUTOFF", "DELIVERING", "COMPLETED", "CANCELLED").contains(value)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BATCH_STATUS", "配送批次状态无效");
        }
        return value;
    }

    private CommunityDtos.BatchView toView(DeliveryBatch item, String pickupPointName) {
        return new CommunityDtos.BatchView(item.getId(), item.getPickupPointId(), pickupPointName,
                item.getBatchDate(), item.getCutoffAt(), item.getStatus(), item.getNote(), item.getCreatedAt());
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
