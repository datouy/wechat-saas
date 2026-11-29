package com.linlituan.saas.ranking;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/rankings")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("marketing.manage")
public class RankingAdminController {
    private final RankingService service;

    public RankingAdminController(RankingService service) {
        this.service = service;
    }

    @GetMapping("/configs")
    public ApiResponse<List<RankingDtos.ConfigView>> configs() {
        return ApiResponse.ok(service.configs(TenantContext.require().tenantId()));
    }

    @PutMapping("/configs/{type}")
    public ApiResponse<RankingDtos.ConfigView> update(@PathVariable String type,
                                                      @Valid @RequestBody RankingDtos.ConfigUpdate request) {
        return ApiResponse.ok(service.update(TenantContext.require().tenantId(), type, request));
    }

    @GetMapping("/preview")
    public ApiResponse<RankingDtos.Board> preview(@RequestParam String type,
                                                  @RequestParam(required = false) Integer days) {
        return ApiResponse.ok(service.board(TenantContext.require().tenantId(), type, days));
    }
}
