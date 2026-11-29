package com.linlituan.saas.wechat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

@Service
public class NotificationOutboxWorker {
    private static final int MAX_ATTEMPTS = 5;
    private final NotificationOutboxRepository outbox;
    private final MemberRepository members;
    private final WechatGateway gateway;
    private final ObjectMapper objectMapper;

    public NotificationOutboxWorker(NotificationOutboxRepository outbox, MemberRepository members,
                                    WechatGateway gateway, ObjectMapper objectMapper) {
        this.outbox = outbox;
        this.members = members;
        this.gateway = gateway;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:15000}")
    @Transactional
    public void processBatch() {
        Instant now = Instant.now();
        for (NotificationOutbox item : outbox.findReadyForDelivery(now, PageRequest.of(0, 20))) {
            deliver(item);
        }
    }

    private void deliver(NotificationOutbox item) {
        try {
            Member member = item.getMemberId() == null ? null
                    : members.findByIdAndTenantId(item.getMemberId(), item.getTenantId()).orElse(null);
            if (member == null) throw new IllegalStateException("会员不存在");
            Map<String, Object> data = readData(item.getPayloadJson());
            gateway.sendSubscribeMessage(item.getTenantId(), member.getOpenid(), item.getTemplateId(),
                    item.getPage(), data);
            item.setStatus(gateway.isMock(item.getTenantId()) ? "MOCKED" : "SENT");
            item.setAttempts(item.getAttempts() + 1);
            item.setSentAt(Instant.now());
            item.setError(null);
            item.setNextAttemptAt(null);
        } catch (Exception ex) {
            int attempts = item.getAttempts() + 1;
            item.setAttempts(attempts);
            item.setError(ex.getMessage() == null ? "发送失败"
                    : ex.getMessage().substring(0, Math.min(500, ex.getMessage().length())));
            if (attempts >= MAX_ATTEMPTS) {
                item.setStatus("DEAD");
                item.setNextAttemptAt(null);
            } else {
                item.setStatus("FAILED");
                item.setNextAttemptAt(Instant.now().plusSeconds(30L * (1L << Math.min(attempts, 6))));
            }
        }
        outbox.save(item);
    }

    private Map<String, Object> readData(String value) {
        try {
            return value == null || value.isBlank() ? Map.of()
                    : objectMapper.readValue(value, new TypeReference<>() {});
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
