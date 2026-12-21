package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final TenantRepository tenants;

    public AuthController(AuthService authService, TenantRepository tenants) {
        this.authService = authService;
        this.tenants = tenants;
    }

    @PostMapping("/login")
    public ApiResponse<AuthDtos.LoginResponse> login(@Valid @RequestBody AuthDtos.LoginRequest request,
                                                     HttpServletRequest servletRequest) {
        return ApiResponse.ok(authService.login(request, ClientDeviceDescriptor.of(
                servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"))));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthDtos.RefreshResponse> refresh(@Valid @RequestBody AuthDtos.RefreshRequest request) {
        return ApiResponse.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) AuthDtos.LogoutRequest request) {
        authService.logout(request == null ? null : request.refreshToken());
        return ApiResponse.ok(null);
    }

    @GetMapping("/sessions")
    public ApiResponse<java.util.List<AuthDtos.SessionView>> sessions(
            @RequestHeader(value = "X-Refresh-Token", required = false) String currentRefreshToken) {
        return ApiResponse.ok(authService.sessions(currentRefreshToken));
    }

    @DeleteMapping("/sessions/others")
    public ApiResponse<AuthDtos.RevokedSessions> revokeOtherSessions(
            @RequestHeader(value = "X-Refresh-Token", required = false) String currentRefreshToken) {
        return ApiResponse.ok(authService.revokeOtherSessions(currentRefreshToken));
    }

    @DeleteMapping("/sessions/{id}")
    public ApiResponse<Void> revokeSession(@PathVariable Long id) {
        authService.revokeSession(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/me")
    public ApiResponse<AuthDtos.UserView> me() {
        return ApiResponse.ok(authService.currentUser());
    }

    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody AuthDtos.ChangePasswordRequest request) {
        authService.changePassword(request);
        return ApiResponse.ok(null);
    }

    @GetMapping("/mfa")
    public ApiResponse<AuthDtos.MfaStatus> mfaStatus() {
        return ApiResponse.ok(authService.mfaStatus());
    }

    @PostMapping("/mfa/setup")
    public ApiResponse<AuthDtos.MfaSetupResponse> setupMfa() {
        return ApiResponse.ok(authService.setupMfa());
    }

    @PostMapping("/mfa/enable")
    public ApiResponse<AuthDtos.MfaStatus> enableMfa(@Valid @RequestBody AuthDtos.MfaCodeRequest request) {
        return ApiResponse.ok(authService.enableMfa(request.code()));
    }

    @DeleteMapping("/mfa")
    public ApiResponse<AuthDtos.MfaStatus> disableMfa(@Valid @RequestBody AuthDtos.MfaDisableRequest request) {
        return ApiResponse.ok(authService.disableMfa(request));
    }
}

