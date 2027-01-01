package com.linlituan.saas.security;

import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.stereotype.Service;

@Service
public class PrincipalAccessService implements PrincipalAccessChecker {
    private final UserAccountRepository users;
    private final MemberRepository members;
    private final AccessStateCache cache;

    public PrincipalAccessService(UserAccountRepository users, MemberRepository members, AccessStateCache cache) {
        this.users = users;
        this.members = members;
        this.cache = cache;
    }

    @Override
    public void requireActive(TenantContext.Context context) {
        if ("MEMBER".equals(context.role())) {
            if (!cache.get("member:" + context.tenantId() + ":" + context.userId(),
                    () -> members.findByIdAndTenantId(context.userId(), context.tenantId())
                            .filter(member -> member.getClosedAt() == null).isPresent()))
                throw new IllegalStateException("会员不存在");
            return;
        }
        if (!cache.get("user:" + context.tenantId() + ":" + context.userId(),
                () -> users.findByIdAndTenantId(context.userId(), context.tenantId())
                        .filter(user -> "ACTIVE".equals(user.getStatus()) && user.getRole().equals(context.role())).isPresent()))
            throw new IllegalStateException("账号不可用");
    }
}
