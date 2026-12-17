package com.linlituan.saas;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.AccessStateCache;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantProvisioningService;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.tenant.TenantService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityReliabilityIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private TenantRepository tenants;
    @Autowired private TenantService tenantService;
    @Autowired private TenantProvisioningService provisioning;

    @Test
    void corsPreflightAllowsIdempotencyKey() throws Exception {
        mvc.perform(options("/api/member/orders")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Content-Type,Idempotency-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                        org.hamcrest.Matchers.containsString("Idempotency-Key")));
    }

    @Test
    void securityHeadersAndNoStoreApiCachePolicyAreApplied() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/admin/dashboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("Permissions-Policy", "camera=(self), microphone=(), geolocation=()"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
    }

    @Test
    void malformedRequestsReturnChineseClientErrorsInsteadOfServerErrors() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"tenantCode\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("请求内容格式不正确"));

        mvc.perform(get("/api/public/assets/not-a-number/key"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"))
                .andExpect(jsonPath("$.message").value("请求参数格式不正确"));

        mvc.perform(post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.TEXT_PLAIN)
                        .content("plain text"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("请求内容类型不受支持"));
    }

    @Test
    void disablingTenantEvictsAvailabilityCache() {
        Tenant tenant = new Tenant();
        tenant.setCode("cache-invalidation"); tenant.setName("缓存失效"); tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(3600)); tenants.saveAndFlush(tenant);
        tenantService.requireUsable(tenant.getId());
        provisioning.updateLifecycle(tenant.getId(), "SUSPENDED", tenant.getExpiresAt());
        assertThrows(ApiException.class, () -> tenantService.requireUsable(tenant.getId()));
    }
}
