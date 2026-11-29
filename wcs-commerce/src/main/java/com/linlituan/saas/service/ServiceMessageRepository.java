package com.linlituan.saas.service;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceMessageRepository extends JpaRepository<ServiceMessage, Long> {
    List<ServiceMessage> findByTenantIdAndConversationIdOrderByCreatedAtAsc(Long tenantId, Long conversationId);
}
