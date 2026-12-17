package com.linlituan.saas;

import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.promotion.seckill.*;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class SeckillRecoveryIntegrationTest {
    @Autowired private SeckillOrderRequestRepository requests;
    @Autowired private SeckillRedisReconciliationWorker reconciliation;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private SeckillRedisService redis;

    @Test
    void failedRequestRemainsEligibleForRedisReconciliation() {
        when(redis.restore(any(), any(), any(), any(), any(Integer.class))).thenReturn(false, true);
        SeckillOrderRequest request = new SeckillOrderRequest();
        request.setTenantId(991L); request.setMemberId(992L); request.setActivityId(993L);
        request.setRequestNo("SK-RECOVERY-TEST"); request.setIdempotencyKey("recovery-test");
        request.setProductId(1L); request.setSkuId(1L); request.setQuantity(1); request.setDeliveryType("PICKUP");
        request.setStatus("FAILED"); request.setAttempts(5); request.setRedisRestored(false);
        requests.saveAndFlush(request);
        SeckillOrderWorker worker = new SeckillOrderWorker(requests, Mockito.mock(OrderService.class), redis, transactionManager);
        worker.process(request.getId());
        assertFalse(requests.findById(request.getId()).orElseThrow().getRedisRestored());

        reconciliation.reconcile();
        assertTrue(requests.findById(request.getId()).orElseThrow().getRedisRestored());
    }

    @Test
    void interruptedProcessingIsNotMarkedAsRestored() {
        SeckillOrderRequest request = new SeckillOrderRequest();
        request.setTenantId(991L); request.setMemberId(992L); request.setActivityId(993L);
        request.setRequestNo("SK-INTERRUPTED-TEST"); request.setIdempotencyKey("interrupted-test");
        request.setProductId(1L); request.setSkuId(1L); request.setQuantity(1); request.setDeliveryType("PICKUP");
        request.setStatus("PROCESSING"); request.setProcessingStartedAt(Instant.now().minusSeconds(60));
        request.setAttempts(4); request.setRedisRestored(false); requests.saveAndFlush(request);
        SeckillOrderWorker worker = new SeckillOrderWorker(requests, Mockito.mock(OrderService.class),
                Mockito.mock(SeckillRedisService.class), transactionManager);
        worker.processPending();
        var restored = requests.findById(request.getId()).orElseThrow();
        assertEquals("FAILED", restored.getStatus()); assertFalse(restored.getRedisRestored());
    }
}
