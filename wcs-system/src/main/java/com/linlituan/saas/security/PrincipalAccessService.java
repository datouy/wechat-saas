package com.linlituan.saas.security;

import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.stereotype.Service;

@Service
public class PrincipalAccessService implements PrincipalAccessChecker {
    private final UserAccountRepository users;
    private final MemberRepository members;

    public PrincipalAccessService(UserAccountRepository users, MemberRepository members) {
        this.users = users;
        this.members = members;
    }

    @Override
    public void requireActive(TenantContext.Context context) {
        if ("MEMBER".equals(context.role())) {
            members.findByIdAndTenantId(context.userId(), context.tenantId())
                    .orElseThrow(() -> new IllegalStateException("会员不存在"));
            return;
        }
        users.findByIdAndTenantId(context.userId(), context.tenantId())
                .filter(user -> "ACTIVE".equals(user.getStatus()) && user.getRole().equals(context.role()))
                .orElseThrow(() -> new IllegalStateException("账号不可用"));
    }
}
