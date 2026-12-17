package com.linlituan.saas.wechat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationOutboxWorker {
    private static final int MAX_ATTEMPTS = 5;
    private final NotificationOutboxRepository outbox;
    private final MemberRepository members;
    private final WechatGateway gateway;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactions;
    private final String owner = UUID.randomUUID().toString();

    public NotificationOutboxWorker(NotificationOutboxRepository outbox, MemberRepository members,
                                    WechatGateway gateway, ObjectMapper objectMapper, PlatformTransactionManager manager) {
        this.outbox = outbox;
        this.members = members;
        this.gateway = gateway;
        this.objectMapper = objectMapper;
        this.transactions = new TransactionTemplate(manager);
        this.transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:15000}")
    @ScheduledJobLocked(key = "notification-outbox", leaseSeconds = 300)
    public void processBatch() {
        for (NotificationOutbox item : outbox.findExpiredClaims(Instant.now().minusSeconds(120), PageRequest.of(0, 20))) {
            transactions.executeWithoutResult(status -> outbox.releaseExpiredClaim(
                    item.getId(), Instant.now().minusSeconds(120), Instant.now().plusSeconds(30)));
        }
        for (NotificationOutbox item : outbox.findReadyForDelivery(Instant.now(), PageRequest.of(0, 20))) processOne(item.getId());
    }

    public void processOne(Long id) {
        NotificationOutbox item = transactions.execute(status -> claim(id));
        if (item == null) return;
        try {
            Member member = members.findByIdAndTenantId(item.getMemberId(), item.getTenantId()).orElseThrow();
            gateway.sendSubscribeMessage(item.getTenantId(), member.getOpenid(), item.getTemplateId(), item.getPage(),
                    readData(item.getPayloadJson()), item.getIdempotencyKey() == null
                            ? "outbox-" + item.getId() : item.getIdempotencyKey());
            transactions.executeWithoutResult(status -> finish(id, gateway.isMock(item.getTenantId()) ? "MOCKED" : "SENT", null));
        } catch (Exception ex) {
            transactions.executeWithoutResult(status -> finish(id, null, ex.getMessage()));
        }
    }

    private NotificationOutbox claim(Long id) {
        return outbox.claim(id, owner, Instant.now()) == 1 ? outbox.findById(id).orElse(null) : null;
    }

    private void finish(Long id, String successStatus, String error) {
        NotificationOutbox item = outbox.findById(id).orElse(null);
        if (item == null || !owner.equals(item.getClaimOwner())) return;
        Instant now = Instant.now();
        int attempts = item.getAttempts() + 1;
        String status = successStatus != null ? successStatus : attempts >= MAX_ATTEMPTS ? "DEAD" : "FAILED";
        String message = successStatus != null ? null : error == null ? "发送失败"
                : error.substring(0, Math.min(500, error.length()));
        Instant retryAt = successStatus != null || attempts >= MAX_ATTEMPTS ? null
                : now.plusSeconds(30L * (1L << Math.min(attempts, 6)));
        int changed = outbox.finishClaim(id, owner, status, successStatus == null ? null : now, retryAt, message);
        if (changed != 1) throw new IllegalStateException("通知任务租约已失效");
    }

    private Map<String, Object> readData(String value) {
        try { return value == null || value.isBlank() ? Map.of() : objectMapper.readValue(value, new TypeReference<>() {}); }
        catch (Exception ex) { return Map.of(); }
    }
}
