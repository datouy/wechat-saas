package com.linlituan.saas.security;

import com.linlituan.saas.common.ApiResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/platform/security")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class PlatformSecurityController {
    private final SecretRotationService rotation;

    public PlatformSecurityController(SecretRotationService rotation) { this.rotation = rotation; }

    @PostMapping("/rotate-secrets")
    public ApiResponse<SecretRotationService.RotationResult> rotateSecrets() {
        return ApiResponse.ok(rotation.rotateAll());
    }
}
