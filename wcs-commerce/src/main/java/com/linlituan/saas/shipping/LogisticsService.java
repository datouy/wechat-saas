package com.linlituan.saas.shipping;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class LogisticsService {
    private final LogisticsTrackRepository tracks;
    private final OrderRepository orders;
    private final LogisticsProviderPort provider;

    public LogisticsService(LogisticsTrackRepository tracks, OrderRepository orders,
                            LogisticsProviderPort provider) {
        this.tracks = tracks;
        this.orders = orders;
        this.provider = provider;
    }

    public List<TrackView> list(Long tenantId, Long orderId) {
        orders.findByIdAndTenantId(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        return tracks.findByTenantIdAndOrderIdOrderByNodeTimeDesc(tenantId, orderId).stream()
                .map(TrackView::from).toList();
    }

    public List<TrackView> listForMember(Long tenantId, Long memberId, Long orderId) {
        Order order = orders.findByIdAndTenantId(orderId, tenantId)
                .filter(item -> item.getMemberId().equals(memberId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        return tracks.findByTenantIdAndOrderIdOrderByNodeTimeDesc(tenantId, order.getId()).stream()
                .map(TrackView::from).toList();
    }

    public TrackView add(Long tenantId, Long orderId, TrackRequest request) {
        Order order = orders.findByIdAndTenantId(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (request == null || request.description() == null || request.description().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "请输入物流节点描述");
        }
        LogisticsTrack track = new LogisticsTrack();
        track.setTenantId(tenantId);
        track.setOrderId(orderId);
        track.setCompany(request.company() == null ? order.getLogisticsCompany() : request.company());
        track.setTrackingNo(request.trackingNo() == null ? order.getLogisticsNo() : request.trackingNo());
        track.setNodeTime(request.nodeTime() == null ? Instant.now() : request.nodeTime());
        track.setDescription(request.description().trim());
        track.setStatus(request.status());
        tracks.save(track);
        return TrackView.from(track);
    }

    public void addSystem(Long tenantId, Long orderId, String company, String trackingNo,
                          String description, String status) {
        LogisticsTrack track = new LogisticsTrack();
        track.setTenantId(tenantId);
        track.setOrderId(orderId);
        track.setCompany(company);
        track.setTrackingNo(trackingNo);
        track.setDescription(description);
        track.setStatus(status);
        tracks.save(track);
    }

    public List<TrackView> sync(Long tenantId, Long orderId, String phone) {
        Order order = orders.findByIdAndTenantId(orderId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "订单不存在"));
        if (order.getLogisticsCompany() == null || order.getLogisticsNo() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "LOGISTICS_MISSING", "订单尚未生成物流单号");
        }
        for (LogisticsProviderPort.ProviderTrack item : provider.query(
                order.getLogisticsCompany(), order.getLogisticsNo(), phone)) {
            if (tracks.existsByTenantIdAndOrderIdAndNodeTimeAndDescription(
                    tenantId, orderId, item.nodeTime(), item.description())) continue;
            LogisticsTrack track = new LogisticsTrack();
            track.setTenantId(tenantId);
            track.setOrderId(orderId);
            track.setCompany(order.getLogisticsCompany());
            track.setTrackingNo(order.getLogisticsNo());
            track.setNodeTime(item.nodeTime());
            track.setDescription(item.description());
            track.setStatus(item.status());
            tracks.save(track);
        }
        return list(tenantId, orderId);
    }

    public record TrackRequest(Instant nodeTime, String company, String trackingNo,
                               String description, String status) {
    }

    public record TrackView(Long id, Instant nodeTime, String company, String trackingNo,
                            String description, String status) {
        static TrackView from(LogisticsTrack item) {
            return new TrackView(item.getId(), item.getNodeTime(), item.getCompany(), item.getTrackingNo(),
                    item.getDescription(), item.getStatus());
        }
    }

    public record SyncRequest(String phone) {
    }
}
