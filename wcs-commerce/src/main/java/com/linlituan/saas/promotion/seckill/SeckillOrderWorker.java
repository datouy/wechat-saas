package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.order.MemberOrderDtos;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

@Service
public class SeckillOrderWorker {
    private static final Logger log = LoggerFactory.getLogger(SeckillOrderWorker.class);
    private final SeckillOrderRequestRepository requests;
    private final OrderService orders;
    private final SeckillRedisService redis;
    private final StringRedisTemplate redisTemplate;
    private final TransactionTemplate transactions;

    public SeckillOrderWorker(SeckillOrderRequestRepository requests, OrderService orders,
                              SeckillRedisService redis, StringRedisTemplate redisTemplate,
                              PlatformTransactionManager transactionManager) {
        this.requests = requests;
        this.orders = orders;
        this.redis = redis;
        this.redisTemplate = redisTemplate;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.seckill.poll-ms:500}",
            initialDelayString = "${app.seckill.initial-delay-ms:1000}")
    public void processPending() {
        drainStream();
        requests.findTop50ByStatusOrderByCreatedAtAsc("REQUESTED")
                .forEach(request -> process(request.getId()));
    }

    public void process(Long requestId) {
        try {
            transactions.executeWithoutResult(status -> processInTransaction(requestId));
        } catch (Exception ex) {
            markFailed(requestId, ex);
        }
    }

    private void processInTransaction(Long requestId) {
        SeckillOrderRequest request = requests.findForUpdate(requestId).orElse(null);
        if (request == null || !"REQUESTED".equals(request.getStatus())) return;
        request.setStatus("PROCESSING");
        requests.save(request);
        Order order = orders.createForMember(request.getTenantId(), request.getMemberId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(
                        request.getProductId(), request.getSkuId(), request.getQuantity())),
                        request.getRemark(), request.getCouponId(), null, request.getDeliveryType(),
                        request.getPickupPointId(), request.getAddressId(), null),
                "seckill-" + request.getRequestNo(), true);
        request.setOrderId(order.getId());
        request.setStatus("COMPLETED");
        request.setErrorMessage(null);
        requests.save(request);
    }

    private void markFailed(Long requestId, Exception failure) {
        try {
            transactions.executeWithoutResult(status -> {
                SeckillOrderRequest request = requests.findForUpdate(requestId).orElse(null);
                if (request == null || "COMPLETED".equals(request.getStatus())) return;
                String message = failure.getMessage() == null ? "秒杀订单创建失败" : failure.getMessage();
                request.setStatus("FAILED");
                request.setErrorMessage(message.substring(0, Math.min(500, message.length())));
                requests.save(request);
                redis.restore(request.getTenantId(), request.getActivityId(),
                        request.getMemberId(), request.getQuantity());
            });
        } catch (Exception ex) {
            log.error("Unable to mark seckill request {} failed: {}", requestId, ex.getMessage());
        }
    }

    private void drainStream() {
        if (!redis.enabled()) return;
        try {
            StreamOperations<String, Object, Object> streams = redisTemplate.opsForStream();
            List<MapRecord<String, Object, Object>> records = streams.read(
                    org.springframework.data.redis.connection.stream.StreamReadOptions.empty().count(20),
                    StreamOffset.latest(SeckillRedisService.STREAM));
            if (records == null) return;
            for (MapRecord<String, Object, Object> record : records) {
                Map<Object, Object> value = record.getValue();
                Object raw = value.get("requestId");
                if (raw != null) process(Long.parseLong(String.valueOf(raw)));
            }
        } catch (Exception ex) {
            log.debug("Seckill stream read skipped; database queue remains authoritative: {}", ex.getMessage());
        }
    }
}
