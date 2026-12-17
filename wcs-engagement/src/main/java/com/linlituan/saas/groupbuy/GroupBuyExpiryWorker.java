package com.linlituan.saas.groupbuy;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

@Component
public class GroupBuyExpiryWorker {
    private static final Logger log = LoggerFactory.getLogger(GroupBuyExpiryWorker.class);
    private final GroupBuySessionRepository sessions;
    private final GroupBuySessionMemberRepository members;
    private final OrderRepository orders;
    private final OrderService orderService;
    private final GroupBuyRefundTaskRepository refundTasks;
    private final GroupBuyRefundTaskService refundTaskService;
    private final TransactionTemplate transaction;

    public GroupBuyExpiryWorker(GroupBuySessionRepository sessions,
                                GroupBuySessionMemberRepository members,
                                OrderRepository orders, OrderService orderService,
                                GroupBuyRefundTaskRepository refundTasks,
                                GroupBuyRefundTaskService refundTaskService,
                                PlatformTransactionManager transactionManager) {
        this.sessions = sessions;
        this.members = members;
        this.orders = orders;
        this.orderService = orderService;
        this.refundTasks = refundTasks;
        this.refundTaskService = refundTaskService;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelayString = "${app.group-buy.poll-ms:60000}",
            initialDelayString = "${app.group-buy.initial-delay-ms:60000}")
    @ScheduledJobLocked(key = "group-buy-expiry", leaseSeconds = 300)
    public void expireSessions() {
        for (GroupBuySession session : sessions
                .findTop100ByStatusAndEndAtBeforeOrderByEndAtAsc("OPEN", Instant.now())) {
            try {
                transaction.executeWithoutResult(status -> expireOne(session.getTenantId(), session.getId()));
                refundTaskService.processSession(session.getTenantId(), session.getId());
            } catch (Exception ex) {
                log.warn("Failed to expire group session {}: {}", session.getId(), ex.getMessage());
            }
        }
    }

    private void expireOne(Long tenantId, Long sessionId) {
        GroupBuySession locked = sessions.findForUpdate(tenantId, sessionId).orElse(null);
        if (locked == null || !"OPEN".equals(locked.getStatus()) || locked.getEndAt().isAfter(Instant.now())) return;
        locked.setStatus("FAILED");
        sessions.save(locked);
        List<GroupBuySessionMember> rows = members
                .findByTenantIdAndSessionIdOrderByJoinedAtAsc(locked.getTenantId(), locked.getId());
        for (GroupBuySessionMember member : rows) {
            if (member.getOrderId() == null) {
                if ("PENDING".equals(member.getPaymentStatus())) {
                    member.setPaymentStatus("CANCELLED");
                    members.save(member);
                }
                continue;
            }
            Order order = orders.findByIdAndTenantId(member.getOrderId(), locked.getTenantId()).orElse(null);
            if (order == null) continue;
            if ("PENDING".equals(order.getStatus())) {
                orderService.cancel(locked.getTenantId(), order.getId(), "拼团超时未成团");
            } else if ("PAID".equals(order.getStatus())) {
                enqueue(locked.getTenantId(), locked.getId(), order.getId());
            }
        }
    }

    private void enqueue(Long tenantId, Long sessionId, Long orderId) {
        if (refundTasks.findByTenantIdAndOrderId(tenantId, orderId).isPresent()) return;
        GroupBuyRefundTask task = new GroupBuyRefundTask();
        task.setTenantId(tenantId);
        task.setSessionId(sessionId);
        task.setOrderId(orderId);
        task.setStatus("PENDING");
        task.setNextAttemptAt(Instant.now());
        refundTasks.save(task);
    }
}
