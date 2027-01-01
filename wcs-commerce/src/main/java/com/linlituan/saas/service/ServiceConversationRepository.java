package com.linlituan.saas.service;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ServiceConversationRepository extends JpaRepository<ServiceConversation, Long> {
    Optional<ServiceConversation> findByTenantIdAndMemberId(Long tenantId, Long memberId);
    Optional<ServiceConversation> findByIdAndTenantId(Long id, Long tenantId);
    List<ServiceConversation> findByTenantIdOrderByLastMessageAtDesc(Long tenantId);
    Page<ServiceConversation> findByTenantIdOrderByLastMessageAtDesc(Long tenantId, Pageable pageable);
    long countByTenantIdAndStatus(Long tenantId, String status);
}
