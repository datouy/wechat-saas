package com.linlituan.saas.service;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceConversationRepository extends JpaRepository<ServiceConversation, Long> {
    Optional<ServiceConversation> findByTenantIdAndMemberId(Long tenantId, Long memberId);
    Optional<ServiceConversation> findByIdAndTenantId(Long id, Long tenantId);
    List<ServiceConversation> findByTenantIdOrderByLastMessageAtDesc(Long tenantId);
    long countByTenantIdAndStatus(Long tenantId, String status);
}
