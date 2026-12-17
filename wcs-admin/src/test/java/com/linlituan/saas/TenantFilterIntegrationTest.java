package com.linlituan.saas;

import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.aop.support.AopUtils;
import org.springframework.stereotype.Service;
import org.springframework.test.context.ActiveProfiles;
import jakarta.persistence.EntityManager;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Import(TenantFilterIntegrationTest.TenantBoundaryProbe.class)
class TenantFilterIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private TenantBoundaryProbe serviceReads;

    @AfterEach void clear() { TenantContext.clear(); }

    @Test
    void repositoryReadsAreScopedUnlessCallerIsAPlatformAdministrator() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Tenant first = tenant("filter-a-" + suffix);
        Tenant second = tenant("filter-b-" + suffix);
        Member own = member(first.getId(), "openid-a-" + suffix);
        Member foreign = member(second.getId(), "openid-b-" + suffix);

        assertTrue(AopUtils.isAopProxy(serviceReads));
        TenantContext.set(new TenantContext.Context(1L, first.getId(), "member-a", "MEMBER"));
        assertTrue(members.findById(own.getId()).isPresent());
        assertFalse(members.findById(foreign.getId()).isPresent());
        assertTrue(serviceReads.find(own.getId()).isPresent());
        assertFalse(serviceReads.find(foreign.getId()).isPresent());
        assertTrue(serviceReads.query(own.getId()).isPresent());
        assertFalse(serviceReads.query(foreign.getId()).isPresent());
        assertTrue(serviceReads.list(first.getId()).stream().allMatch(row -> row.getTenantId().equals(first.getId())));
        assertTrue(serviceReads.list(second.getId()).isEmpty());

        TenantContext.set(new TenantContext.Context(2L, first.getId(), "platform", "PLATFORM_ADMIN"));
        assertTrue(serviceReads.find(own.getId()).isPresent());
        assertTrue(serviceReads.find(foreign.getId()).isPresent());
    }

    @Service
    static class TenantBoundaryProbe {
        private final MemberRepository members;
        private final EntityManager entityManager;

        TenantBoundaryProbe(MemberRepository members, EntityManager entityManager) {
            this.members = members;
            this.entityManager = entityManager;
        }

        public java.util.Optional<Member> find(Long id) { return members.findById(id); }

        public java.util.List<Member> list(Long tenantId) { return members.findByTenantId(tenantId); }

        public java.util.Optional<Member> query(Long id) {
            return entityManager.createQuery("select m from Member m where m.id = :id", Member.class)
                    .setParameter("id", id)
                    .getResultStream()
                    .findFirst();
        }
    }

    private Tenant tenant(String code) {
        Tenant tenant = new Tenant(); tenant.setCode(code); tenant.setName(code); tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(3600)); return tenants.saveAndFlush(tenant);
    }

    private Member member(Long tenantId, String openid) {
        Member member = new Member(); member.setTenantId(tenantId); member.setOpenid(openid);
        member.setNickname("filter-test"); member.setPhone(""); member.setPoints(0L);
        member.setTotalSpentCent(0L); member.setOrderCount(0); return members.saveAndFlush(member);
    }
}
