package com.linlituan.saas.groupbuy;

import com.linlituan.saas.order.OrderRefund;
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
public class GroupBuyRefundTaskService {
    private static final Logger log = LoggerFactory.getLogger(GroupBuyRefundTaskService.class);
    private final GroupBuyRefundTaskRepository tasks;
    private final OrderService orders;
    private final TransactionTemplate transaction;

    public GroupBuyRefundTaskService(GroupBuyRefundTaskRepository tasks, OrderService orders,
                                     PlatformTransactionManager transactionManager) {
        this.tasks = tasks;
        this.orders = orders;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.group-buy.refund-poll-ms:30000}",
            initialDelayString = "${app.group-buy.refund-initial-delay-ms:30000}")
    @ScheduledJobLocked(key = "group-buy-refunds", leaseSeconds = 300)
    public void processDue() {
        for (GroupBuyRefundTask task : tasks.findTop100ByStatusInAndNextAttemptAtBeforeOrderByCreatedAtAsc(
                List.of("PENDING", "RETRY", "PROCESSING"), Instant.now())) processOne(task.getId());
    }

    public void processSession(Long tenantId, Long sessionId) {
        for (GroupBuyRefundTask task : tasks.findByTenantIdAndSessionIdOrderByIdAsc(tenantId, sessionId)) {
            processOne(task.getId());
        }
    }

    private void processOne(Long id) {
        Instant now = Instant.now();
        Integer claimed = transaction.execute(status -> tasks.claim(id, now, now.plusSeconds(90)));
        if (claimed == null || claimed == 0) return;
        GroupBuyRefundTask task = tasks.findById(id).orElse(null);
        if (task == null) return;
        try {
            OrderRefund refund = orders.refund(task.getTenantId(), task.getOrderId(), null,
                    "拼团超时未成团自动退款", "group-fail-" + task.getSessionId() + "-" + task.getOrderId());
            // Only SUCCESS is money in the customer's hands. PROCESSING is tracked by refund reconciliation,
            // while a FAILED result must remain retryable rather than being falsely reported as DONE.
            if (refund == null || !"SUCCESS".equals(refund.getStatus())) {
                throw new IllegalStateException("退款尚未到账，当前状态：" + (refund == null ? "未知" : refund.getStatus()));
            }
            transaction.executeWithoutResult(status -> {
                GroupBuyRefundTask current = tasks.findById(id).orElseThrow();
                current.setStatus("DONE");
                current.setLastError(null);
                current.setNextAttemptAt(Instant.now());
                tasks.save(current);
            });
            log.info("Group-buy refund submitted for order {} as {}", task.getOrderId(), refund.getRefundNo());
        } catch (Exception ex) {
            transaction.executeWithoutResult(status -> {
                GroupBuyRefundTask current = tasks.findById(id).orElseThrow();
                int attempts = current.getAttempts();
                current.setStatus("RETRY");
                current.setNextAttemptAt(Instant.now().plusSeconds(Math.min(3600, 15L * (1L << Math.min(attempts, 7)))));
                String message = ex.getMessage() == null ? "退款任务执行失败" : ex.getMessage();
                current.setLastError(message.substring(0, Math.min(500, message.length())));
                tasks.save(current);
            });
            log.warn("Group-buy refund task {} failed: {}", id, ex.getMessage());
        }
    }
}
