package com.linlituan.saas;

import com.linlituan.saas.auth.*;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.JwtService;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.security.UserAccessTokenStateChecker;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class AuthSecurityIntegrationTest {
    @Autowired private AuthService auth;
    @Autowired private TotpService totp;
    @Autowired private JwtService jwt;
    @Autowired private UserAccountRepository users;
    @Autowired private TenantRepository tenants;
    @Autowired private PasswordEncoder passwords;
    @Autowired private UserAccessTokenStateChecker accessState;

    @AfterEach void clear() { TenantContext.clear(); }

    @Test
    void refreshTokenRotatesAndReplayRevokesTheFamily() {
        Fixture fixture = fixture("auth-refresh", "OWNER");
        var login = auth.login(new AuthDtos.LoginRequest(fixture.tenant.getCode(), fixture.user.getUsername(),
                "password-123", null), "127.0.0.1");
        Long version = jwt.parse(login.token()).get("ver", Number.class).longValue();
        assertTrue(version >= 0);
        var refreshed = auth.refresh(login.refreshToken());
        assertNotNull(refreshed.token());
        assertNotEquals(login.refreshToken(), refreshed.refreshToken());

        ApiException replay = assertThrows(ApiException.class, () -> auth.refresh(login.refreshToken()));
        assertEquals("REFRESH_INVALID", replay.getCode());
        ApiException familyRevoked = assertThrows(ApiException.class, () -> auth.refresh(refreshed.refreshToken()));
        assertEquals("REFRESH_INVALID", familyRevoked.getCode());
    }

    @Test
    void passwordAndRoleChangesInvalidateAccessAndRefreshTokens() {
        Fixture fixture = fixture("auth-invalidation", "OWNER");
        var login = auth.login(new AuthDtos.LoginRequest(fixture.tenant.getCode(), fixture.user.getUsername(),
                "password-123", null), "127.0.0.2");
        TenantContext.set(new TenantContext.Context(fixture.user.getId(), fixture.tenant.getId(),
                fixture.user.getUsername(), fixture.user.getRole()));
        auth.changePassword(new AuthDtos.ChangePasswordRequest("password-123", "next-password-456"));
        TenantContext.clear();
        assertEquals("REFRESH_INVALID", assertThrows(ApiException.class,
                () -> auth.refresh(login.refreshToken())).getCode());
        assertEquals(1L, users.findById(fixture.user.getId()).orElseThrow().getTokenVersion());
        assertFalse(accessState.isCurrent(fixture.user.getId(), fixture.tenant.getId(), version(login.token())));
    }

    @Test
    void platformAdminMfaIsRequiredAtLogin() {
        Fixture fixture = fixture("auth-mfa", "PLATFORM_ADMIN");
        TenantContext.set(new TenantContext.Context(fixture.user.getId(), fixture.tenant.getId(),
                fixture.user.getUsername(), "PLATFORM_ADMIN"));
        var setup = auth.setupMfa();
        String code = totp.generate(setup.secret(), Instant.now().getEpochSecond() / 30);
        assertTrue(auth.enableMfa(code).enabled());
        TenantContext.clear();

        ApiException missing = assertThrows(ApiException.class, () -> auth.login(
                new AuthDtos.LoginRequest(fixture.tenant.getCode(), fixture.user.getUsername(),
                        "password-123", null), "127.0.0.3"));
        assertEquals("MFA_REQUIRED", missing.getCode());
        AuthDtos.LoginResponse success = auth.login(new AuthDtos.LoginRequest(
                fixture.tenant.getCode(), fixture.user.getUsername(), "password-123", code), "127.0.0.3");
        assertTrue(success.mfaEnabled());
    }

    @Test
    void repeatedLoginFailuresAreRateLimited() {
        Fixture fixture = fixture("auth-rate", "OWNER");
        for (int i = 0; i < 5; i++) {
            assertThrows(ApiException.class, () -> auth.login(new AuthDtos.LoginRequest(
                    fixture.tenant.getCode(), fixture.user.getUsername(), "wrong-password", null), "127.0.0.4"));
        }
        ApiException blocked = assertThrows(ApiException.class, () -> auth.login(new AuthDtos.LoginRequest(
                fixture.tenant.getCode(), fixture.user.getUsername(), "password-123", null), "127.0.0.4"));
        assertEquals("LOGIN_RATE_LIMITED", blocked.getCode());
    }

    private Fixture fixture(String code, String role) {
        Tenant tenant = new Tenant();
        tenant.setCode(code); tenant.setName(code); tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(86400)); tenants.saveAndFlush(tenant);
        UserAccount user = new UserAccount();
        user.setTenantId(tenant.getId()); user.setUsername("admin-" + code); user.setDisplayName("管理员");
        user.setRole(role); user.setStatus("ACTIVE"); user.setPasswordHash(passwords.encode("password-123"));
        user.setTokenVersion(0L); user.setMfaEnabled(false); users.saveAndFlush(user);
        return new Fixture(tenant, user);
    }

    private record Fixture(Tenant tenant, UserAccount user) { }

    private long version(String token) {
        Number value = jwt.parse(token).get("ver", Number.class);
        return value == null ? 0L : value.longValue();
    }
}
