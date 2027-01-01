package com.linlituan.saas.auth;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.CookieValue;

import java.time.Duration;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String REFRESH_COOKIE = "wechat_saas_admin_refresh";
    private final AuthService authService;
    private final TenantRepository tenants;
    private final Environment environment;

    public AuthController(AuthService authService, TenantRepository tenants, Environment environment) {
        this.authService = authService;
        this.tenants = tenants;
        this.environment = environment;
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthDtos.SessionLoginResponse>> login(
            @Valid @RequestBody AuthDtos.LoginRequest request, HttpServletRequest servletRequest) {
        AuthDtos.LoginResponse result = authService.login(request, ClientDeviceDescriptor.of(
                servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent")));
        return withRefreshCookie(ApiResponse.ok(new AuthDtos.SessionLoginResponse(result.token(),
                result.expiresIn(), result.user(), result.tenant(), result.mfaEnabled())), result.refreshToken());
    }

    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<AuthDtos.SessionRefreshResponse>> refresh(
            @RequestBody(required = false) AuthDtos.RefreshRequest request,
            @CookieValue(value = REFRESH_COOKIE, required = false) String cookieToken) {
        String token = cookieToken == null || cookieToken.isBlank()
                ? request == null ? null : request.refreshToken() : cookieToken;
        if (token == null || token.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "REFRESH_REQUIRED", "登录状态已失效，请重新登录");
        }
        AuthDtos.RefreshResponse result = authService.refresh(token);
        return withRefreshCookie(ApiResponse.ok(new AuthDtos.SessionRefreshResponse(result.token(), result.expiresIn())),
                result.refreshToken());
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(@RequestBody(required = false) AuthDtos.LogoutRequest request,
                                                    @CookieValue(value = REFRESH_COOKIE, required = false) String cookieToken) {
        String token = cookieToken == null || cookieToken.isBlank()
                ? request == null ? null : request.refreshToken() : cookieToken;
        authService.logout(token);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .body(ApiResponse.ok(null));
    }

    @GetMapping("/sessions")
    public ApiResponse<java.util.List<AuthDtos.SessionView>> sessions(
            @RequestHeader(value = "X-Refresh-Token", required = false) String currentRefreshToken,
            @CookieValue(value = REFRESH_COOKIE, required = false) String cookieToken) {
        return ApiResponse.ok(authService.sessions(preferCookie(cookieToken, currentRefreshToken)));
    }

    @DeleteMapping("/sessions/others")
    public ApiResponse<AuthDtos.RevokedSessions> revokeOtherSessions(
            @RequestHeader(value = "X-Refresh-Token", required = false) String currentRefreshToken,
            @CookieValue(value = REFRESH_COOKIE, required = false) String cookieToken) {
        return ApiResponse.ok(authService.revokeOtherSessions(preferCookie(cookieToken, currentRefreshToken)));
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

    private <T> ResponseEntity<ApiResponse<T>> withRefreshCookie(ApiResponse<T> body, String token) {
        long days = environment.getProperty("app.jwt.refresh-days", Long.class, 30L);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,
                refreshCookie(token, Duration.ofDays(Math.max(1, days))).toString()).body(body);
    }

    private ResponseCookie refreshCookie(String token, Duration maxAge) {
        boolean secure = environment.getProperty("app.cookie.secure", Boolean.class, true);
        return ResponseCookie.from(REFRESH_COOKIE, token == null ? "" : token)
                .httpOnly(true).secure(secure).sameSite("Strict").path("/api/auth")
                .maxAge(maxAge).build();
    }

    private String preferCookie(String cookie, String fallback) {
        return cookie == null || cookie.isBlank() ? fallback : cookie;
    }
}

