package com.linlituan.saas.member;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrivacyConsentRepository extends JpaRepository<PrivacyConsent, Long> {
    Optional<PrivacyConsent> findByTenantIdAndMemberIdAndPolicyVersion(
            Long tenantId, Long memberId, String policyVersion);
    List<PrivacyConsent> findTop200ByTenantIdOrderByCreatedAtDesc(Long tenantId);
}
