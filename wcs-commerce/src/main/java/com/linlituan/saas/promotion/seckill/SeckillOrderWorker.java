package com.linlituan.saas.promotion.seckill;

import com.linlituan.saas.order.MemberOrderDtos;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.List;

@Service
public class SeckillOrderWorker {
    private static final Logger log = LoggerFactory.getLogger(SeckillOrderWorker.class);
    private static final int MAX_ATTEMPTS = 5;
    private final SeckillOrderRequestRepository requests;
    private final OrderService orders;
    private final SeckillRedisService redis;
    private final TransactionTemplate transactions;

    public SeckillOrderWorker(SeckillOrderRequestRepository requests, OrderService orders,
                              SeckillRedisService redis, PlatformTransactionManager transactionManager) {
        this.requests = requests; this.orders = orders; this.redis = redis;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.seckill.poll-ms:500}", initialDelayString = "${app.seckill.initial-delay-ms:1000}")
    @ScheduledJobLocked(key = "seckill-order", leaseSeconds = 300)
    public void processPending() {
        for (SeckillOrderRequest row : requests.findExpiredProcessing(Instant.now().minusSeconds(30))) {
            transactions.executeWithoutResult(status -> releaseExpired(row.getId()));
        }
        requests.findTop50ByStatusOrderByCreatedAtAsc("REQUESTED").forEach(row -> process(row.getId()));
    }

    public void process(Long requestId) {
        try { transactions.executeWithoutResult(status -> processInTransaction(requestId)); }
        catch (Exception ex) { markFailed(requestId, ex); }
    }

    private void processInTransaction(Long requestId) {
        SeckillOrderRequest request = requests.findForUpdate(requestId).orElse(null);
        if (request == null || !"REQUESTED".equals(request.getStatus())) return;
        request.setStatus("PROCESSING"); request.setProcessingStartedAt(Instant.now()); requests.save(request);
        Order order = orders.createForMember(request.getTenantId(), request.getMemberId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(
                        request.getProductId(), request.getSkuId(), request.getQuantity())), request.getRemark(),
                        request.getCouponId(), null, request.getDeliveryType(), request.getPickupPointId(),
                        request.getAddressId(), null), "seckill-" + request.getRequestNo(), true);
        request.setOrderId(order.getId()); request.setStatus("COMPLETED"); request.setErrorMessage(null); requests.save(request);
    }

    private void releaseExpired(Long id) {
        SeckillOrderRequest request = requests.findForUpdate(id).orElse(null);
        if (request == null || !"PROCESSING".equals(request.getStatus())
                || request.getProcessingStartedAt().isAfter(Instant.now().minusSeconds(30))) return;
        int attempts = request.getAttempts() + 1;
        request.setAttempts(attempts); request.setProcessingStartedAt(null);
        request.setStatus(attempts >= MAX_ATTEMPTS ? "FAILED" : "REQUESTED");
        request.setErrorMessage("订单创建中断，等待恢复");
        if (attempts >= MAX_ATTEMPTS) restoreFinalReservation(request);
        requests.save(request);
    }

    private void markFailed(Long requestId, Exception failure) {
        try { transactions.executeWithoutResult(status -> {
            SeckillOrderRequest request = requests.findForUpdate(requestId).orElse(null);
            if (request == null || "COMPLETED".equals(request.getStatus())) return;
            int attempts = request.getAttempts() + 1;
            request.setAttempts(attempts); request.setProcessingStartedAt(null);
            String message = failure.getMessage() == null ? "秒杀订单创建失败" : failure.getMessage();
            request.setErrorMessage(message.substring(0, Math.min(500, message.length())));
            boolean retryable = attempts < MAX_ATTEMPTS;
            request.setStatus(retryable ? "REQUESTED" : "FAILED");
            if (!retryable) restoreFinalReservation(request);
            requests.save(request);
        }); } catch (Exception ex) { log.error("Unable to mark seckill request {} failed: {}", requestId, ex.getMessage()); }
    }

    private void restoreFinalReservation(SeckillOrderRequest request) {
        if (Boolean.TRUE.equals(request.getRedisRestored())) return;
        request.setRedisRestored(redis.restore(request.getTenantId(), request.getActivityId(),
                request.getMemberId(), request.getId(), request.getQuantity()));
    }
}
