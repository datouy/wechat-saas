package com.linlituan.saas.member;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.AccessStateCache;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class PrivacyConsentService {
    private static final List<String> SUPPORTED_SCOPES = List.of("profile", "order", "delivery", "marketing", "personalization");
    private static final Set<String> OPTIONAL_SCOPES = Set.of("marketing", "personalization");
    private final PrivacyConsentRepository consents;
    private final MemberRepository members;
    private final ObjectMapper objectMapper;
    private final AuditService audit;
    private final AccessStateCache accessCache;
    private final String policyVersion;
    private final List<String> requiredScopes;
    private final String policyTitle;
    private final String policyUrl;
    private final String privacyContact;
    private final int retentionDays;

    public PrivacyConsentService(PrivacyConsentRepository consents, MemberRepository members,
                                 ObjectMapper objectMapper, AuditService audit, AccessStateCache accessCache,
                                 Environment environment) {
        this.consents = consents;
        this.members = members;
        this.objectMapper = objectMapper;
        this.audit = audit;
        this.accessCache = accessCache;
        this.policyVersion = environment.getProperty("app.privacy.policy-version", "2026-11");
        this.requiredScopes = sanitizeScopes(List.of(environment.getProperty("app.privacy.required-scopes",
                "profile,order,delivery").split(",")));
        this.policyTitle = environment.getProperty("app.privacy.policy-title", "会员隐私保护政策");
        this.policyUrl = environment.getProperty("app.privacy.policy-url", "");
        this.privacyContact = environment.getProperty("app.privacy.contact", "请通过小程序内经营者公示渠道联系我们");
        this.retentionDays = environment.getProperty("app.privacy.retention-days", Integer.class, 1095);
    }

    public PolicyView policy(Long tenantId, Long memberId) {
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElse(null);
        return new PolicyView(policyVersion, policyTitle, policyUrl, privacyContact, retentionDays,
                requiredScopes, List.copyOf(OPTIONAL_SCOPES),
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
        // The consent row has a unique (tenant, member, policy version) key. Lock the member
        // first so two simultaneous policy requests update one row instead of racing an insert.
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElseGet(PrivacyConsent::new);
        consent.setTenantId(tenantId);
        consent.setMemberId(memberId);
        consent.setPolicyVersion(policyVersion);
        List<String> requestedScopes = request.scopes() == null || request.scopes().isEmpty()
                ? (request.granted() ? requiredScopes : List.copyOf(OPTIONAL_SCOPES))
                : request.scopes();
        if (!SUPPORTED_SCOPES.containsAll(requestedScopes) || requestedScopes.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PRIVACY_SCOPE", "授权范围无效");
        }
        Set<String> effectiveScopes = new LinkedHashSet<>();
        if (consent.getId() != null && "GRANTED".equals(consent.getStatus())) {
            effectiveScopes.addAll(read(consent.getScopesJson()));
        }
        if (request.granted()) effectiveScopes.addAll(requestedScopes);
        else effectiveScopes.removeAll(requestedScopes);
        consent.setScopesJson(write(List.copyOf(effectiveScopes)));
        consent.setStatus(effectiveScopes.isEmpty() ? "REVOKED" : "GRANTED");
        consent.setIpAddress(trim(ip, 64));
        consent.setUserAgent(trim(userAgent, 300));
        if (request.granted()) {
            if (consent.getGrantedAt() == null) consent.setGrantedAt(Instant.now());
            consent.setRevokedAt(null);
        } else {
            consent.setRevokedAt(Instant.now());
        }
        consent = consents.save(consent);
        accessCache.evictPrivacy(tenantId, memberId);
        audit.recordAsSystem(tenantId, "privacy.consent", "member", String.valueOf(memberId),
                Map.of("version", policyVersion, "status", consent.getStatus()));
        return ConsentView.from(consent, read(consent.getScopesJson()));
    }

    public List<ConsentView> list(Long tenantId) {
        return consents.findTop200ByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(item -> ConsentView.from(item, read(item.getScopesJson()))).toList();
    }

    public boolean allows(Long tenantId, Long memberId, String scope) {
        return accessCache.get("privacy:" + tenantId + ":" + memberId + ":" + scope,
                () -> consentAllows(tenantId, memberId, scope));
    }

    private boolean consentAllows(Long tenantId, Long memberId, String scope) {
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElse(null);
        return consent != null && "GRANTED".equals(consent.getStatus())
                && read(consent.getScopesJson()).contains(scope);
    }

    @Transactional
    public void scrubMember(Long tenantId, Long memberId) {
        PrivacyConsent consent = consents.findByTenantIdAndMemberIdAndPolicyVersion(
                tenantId, memberId, policyVersion).orElse(null);
        if (consent == null) return;
        consent.setScopesJson("[]");
        consent.setStatus("REVOKED");
        consent.setIpAddress(null);
        consent.setUserAgent(null);
        consent.setRevokedAt(Instant.now());
        consents.save(consent);
    }

    private List<String> sanitizeScopes(List<String> values) {
        List<String> cleaned = values.stream().map(String::trim).filter(SUPPORTED_SCOPES::contains)
                .distinct().toList();
        return cleaned.isEmpty() ? List.of("profile", "order", "delivery") : cleaned;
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
    public record PolicyView(String policyVersion, String policyTitle, String policyUrl, String privacyContact,
                             int retentionDays, List<String> requiredScopes, List<String> optionalScopes, String status,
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
