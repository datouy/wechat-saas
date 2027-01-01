package com.linlituan.saas.service;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class CustomerService {
    private final ServiceConversationRepository conversations;
    private final ServiceMessageRepository messages;
    private final MemberRepository members;

    public CustomerService(ServiceConversationRepository conversations, ServiceMessageRepository messages,
                           MemberRepository members) {
        this.conversations = conversations;
        this.messages = messages;
        this.members = members;
    }

    @Transactional
    public ConversationView mine(Long tenantId, Long memberId) {
        // Serialize the first page load for one member. Both concurrent requests otherwise miss
        // this row and one of them fails on the unique (tenant_id, member_id) constraint.
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        ServiceConversation conversation = conversations.findByTenantIdAndMemberId(tenantId, memberId)
                .orElseGet(() -> createConversation(tenantId, memberId));
        return conversationView(conversation, memberId);
    }

    public List<ConversationView> list(Long tenantId) {
        return list(tenantId, 0, 50);
    }

    public List<ConversationView> list(Long tenantId, int page, int size) {
        return conversations.findByTenantIdOrderByLastMessageAtDesc(tenantId,
                        org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))))
                .getContent().stream()
                .map(item -> conversationView(item, null)).toList();
    }

    @Transactional
    public ConversationView claim(Long tenantId, Long conversationId, Long userId) {
        ServiceConversation conversation = conversations.findByIdAndTenantId(conversationId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会话不存在"));
        conversation.setAssignedUserId(userId);
        conversation.setStatus("OPEN");
        return conversationView(conversations.save(conversation), null);
    }

    @Transactional
    public ConversationView close(Long tenantId, Long conversationId) {
        ServiceConversation conversation = conversations.findByIdAndTenantId(conversationId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会话不存在"));
        conversation.setStatus("CLOSED");
        return conversationView(conversations.save(conversation), null);
    }

    @Transactional
    public MessageView send(Long tenantId, Long conversationId, String senderType,
                            Long senderId, String content, Long memberId) {
        if (content == null || content.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "消息不能为空");
        }
        ServiceConversation conversation = conversations.findByIdAndTenantId(conversationId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会话不存在"));
        if (memberId != null && !conversation.getMemberId().equals(memberId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "无权访问该会话");
        }
        ServiceMessage message = new ServiceMessage();
        message.setTenantId(tenantId);
        message.setConversationId(conversation.getId());
        message.setSenderType(senderType);
        message.setSenderId(senderId);
        message.setContent(content.trim().substring(0, Math.min(2000, content.trim().length())));
        messages.save(message);
        conversation.setLastMessageAt(Instant.now());
        conversation.setStatus("OPEN");
        conversations.save(conversation);
        return MessageView.from(message);
    }

    private ServiceConversation createConversation(Long tenantId, Long memberId) {
        members.findByIdAndTenantId(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "会员不存在"));
        ServiceConversation conversation = new ServiceConversation();
        conversation.setTenantId(tenantId);
        conversation.setMemberId(memberId);
        conversation.setStatus("OPEN");
        return conversations.save(conversation);
    }

    private ConversationView conversationView(ServiceConversation conversation, Long memberId) {
        Member member = members.findByIdAndTenantId(conversation.getMemberId(), conversation.getTenantId())
                .orElse(null);
        List<MessageView> rows = messages.findByTenantIdAndConversationIdOrderByCreatedAtAsc(
                conversation.getTenantId(), conversation.getId()).stream().map(MessageView::from).toList();
        return new ConversationView(conversation.getId(), conversation.getMemberId(),
                member == null ? "会员" : member.getNickname(), conversation.getStatus(),
                conversation.getAssignedUserId(), conversation.getLastMessageAt(), rows);
    }

    public record ConversationView(Long id, Long memberId, String memberName, String status,
                                   Long assignedUserId, Instant lastMessageAt, List<MessageView> messages) {
    }

    public record MessageView(Long id, String senderType, Long senderId, String content, Instant createdAt) {
        static MessageView from(ServiceMessage message) {
            return new MessageView(message.getId(), message.getSenderType(), message.getSenderId(),
                    message.getContent(), message.getCreatedAt());
        }
    }

    public record SendRequest(String content) {
    }
}
