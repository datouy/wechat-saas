package com.linlituan.saas.wechat;

import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.security.JwtService;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantService;
import com.linlituan.saas.inventory.TenantQuotaService;
import com.linlituan.saas.auth.RefreshTokenService;
import com.linlituan.saas.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WechatAuthService {
    private final WechatGateway gateway;
    private final MemberRepository members;
    private final JwtService jwtService;
    private final TenantService tenantService;
    private final TenantQuotaService quotas;
    private final RefreshTokenService refreshTokens;

    public WechatAuthService(WechatGateway gateway, MemberRepository members,
                             JwtService jwtService, TenantService tenantService,
                             TenantQuotaService quotas, RefreshTokenService refreshTokens) {
        this.gateway = gateway;
        this.members = members;
        this.jwtService = jwtService;
        this.tenantService = tenantService;
        this.quotas = quotas;
        this.refreshTokens = refreshTokens;
    }

    @Transactional
    public WechatDtos.LoginResponse login(String tenantCode, String code) {
        Tenant tenant = tenantService.requireByCode(tenantCode);
        WechatGateway.CodeSession session = gateway.code2Session(tenant.getId(), code);
        Member member = members.findByTenantIdAndOpenid(tenant.getId(), session.openid()).orElse(null);
        if (member == null) {
            quotas.assertMember(tenant.getId());
            // Quota checking locks the tenant row. Re-read with a current locking read after that
            // wait: an ordinary SELECT under REPEATABLE READ keeps the pre-wait snapshot and would
            // miss the member inserted by the request that just committed.
            member = members.findByTenantIdAndOpenidForUpdate(tenant.getId(), session.openid()).orElse(null);
        }
        if (member == null) {
            member = new Member();
            member.setTenantId(tenant.getId());
            member.setOpenid(session.openid());
            member.setNickname("邻居" + session.openid().substring(Math.max(0, session.openid().length() - 4)));
            member.setPhone("");
            member.setPoints(0L);
            member.setTotalSpentCent(0L);
            member.setOrderCount(0);
            member = members.save(member);
        }
        String token = jwtService.issueMember(member.getId(), tenant.getId(), member.getOpenid(), member.getNickname());
        RefreshTokenService.Issued refresh = refreshTokens.issue("MEMBER", member.getId(), tenant.getId(), 0L);
        return new WechatDtos.LoginResponse(token, refresh.refreshToken(), jwtService.accessExpirationSeconds(),
                new WechatDtos.MemberView(member.getId(), member.getNickname(), mask(member.getOpenid())),
                new WechatDtos.TenantView(tenant.getId(), tenant.getCode(), tenant.getName()),
                gateway.isMock(tenant.getId()));
    }

    @Transactional
    public WechatDtos.RefreshResponse refresh(String refreshToken) {
        RefreshTokenService.Rotated rotated = refreshTokens.rotate(refreshToken, principal ->
                "MEMBER".equals(principal.type()) && members.findByIdAndTenantId(
                        principal.id(), principal.tenantId()).filter(member -> member.getClosedAt() == null).isPresent());
        Member member = members.findByIdAndTenantId(rotated.principal().id(), rotated.principal().tenantId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_INVALID", "登录状态已失效，请重新登录"));
        String token = jwtService.issueMember(member.getId(), member.getTenantId(), member.getOpenid(), member.getNickname());
        return new WechatDtos.RefreshResponse(token, rotated.refreshToken(), jwtService.accessExpirationSeconds());
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.revoke(refreshToken);
    }

    private String mask(String openid) {
        if (openid == null || openid.length() <= 8) return openid;
        return openid.substring(0, 4) + "****" + openid.substring(openid.length() - 4);
    }
}

