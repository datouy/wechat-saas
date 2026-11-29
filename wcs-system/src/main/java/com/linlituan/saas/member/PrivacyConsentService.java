package com.linlituan.saas.member;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class PrivacyConsentService {
    private final PrivacyConsentRepository consents;
    private final MemberRepository members;
    private final ObjectMapper objectMapper;
    private final AuditService audit;
    private final String policyVersion;
    private final List<String> requiredScopes;

    public PrivacyConsentService(PrivacyConsentRepository consents, MemberRepository members,
                                 ObjectMapper objectMapper, AuditService audit, Environment environment) {
        this.consents = consents;
        this.members = members;
        this.objectMapper = objectMapper;
        this.audit = audit;
        this.policyVersion = environment.getProperty("app.privacy.policy-version", "2026-11");
        this.requiredScopes = List.of(environment.getProperty("app.privacy.required-scopes",
                "profile,order,delivery,marketing").split(","));
    }

    public PolicyView policy(Long tenantId, Long memberId) {
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElse(null);
        return new PolicyView(policyVersion, requiredScopes,
                consent == null ? "NOT_GRANTED" : consent.getStatus(),
                consent == null ? null : read(consent.getScopesJson()),
                consent == null ? null : consent.getGrantedAt(),
                consent == null ? null : consent.getRevokedAt());
    }

    @Transactional
    public ConsentView consent(Long tenantId, Long memberId, ConsentRequest request,
                               String ip, String userAgent) {
        if (request == null || !policyVersion.equals(request.policyVersion()) || request.granted() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PRIVACY_VERSION", "隐私政策版本无效，请刷新后重试");
        }
        members.findByIdAndTenantId(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElseGet(PrivacyConsent::new);
        consent.setTenantId(tenantId);
        consent.setMemberId(memberId);
        consent.setPolicyVersion(policyVersion);
        consent.setScopesJson(write(request.scopes() == null || request.scopes().isEmpty()
                ? requiredScopes : request.scopes()));
        consent.setStatus(request.granted() ? "GRANTED" : "REVOKED");
        consent.setIpAddress(trim(ip, 64));
        consent.setUserAgent(trim(userAgent, 300));
        if (request.granted()) {
            consent.setGrantedAt(Instant.now());
            consent.setRevokedAt(null);
        } else {
            consent.setRevokedAt(Instant.now());
        }
        consent = consents.save(consent);
        audit.recordAsSystem(tenantId, "privacy.consent", "member", String.valueOf(memberId),
                Map.of("version", policyVersion, "status", consent.getStatus()));
        return ConsentView.from(consent, read(consent.getScopesJson()));
    }

    public List<ConsentView> list(Long tenantId) {
        return consents.findTop200ByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(item -> ConsentView.from(item, read(item.getScopesJson()))).toList();
    }

    public boolean allows(Long tenantId, Long memberId, String scope) {
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElse(null);
        return consent != null && "GRANTED".equals(consent.getStatus())
                && read(consent.getScopesJson()).contains(scope);
    }

    private String write(List<String> scopes) {
        try { return objectMapper.writeValueAsString(scopes); }
        catch (Exception ex) { return "[]"; }
    }

    private List<String> read(String value) {
        try { return objectMapper.readValue(value == null ? "[]" : value, new TypeReference<>() {}); }
        catch (Exception ex) { return List.of(); }
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        return value.substring(0, Math.min(max, value.length()));
    }

    public record ConsentRequest(String policyVersion, Boolean granted, List<String> scopes) { }
    public record PolicyView(String policyVersion, List<String> requiredScopes, String status,
                             List<String> grantedScopes, Instant grantedAt, Instant revokedAt) { }
    public record ConsentView(Long id, Long memberId, String policyVersion, List<String> scopes,
                              String status, Instant grantedAt, Instant revokedAt,
                              String ipAddress, Instant createdAt) {
        static ConsentView from(PrivacyConsent item, List<String> scopes) {
            return new ConsentView(item.getId(), item.getMemberId(), item.getPolicyVersion(), scopes,
                    item.getStatus(), item.getGrantedAt(), item.getRevokedAt(), item.getIpAddress(),
                    item.getCreatedAt());
        }
    }
}
