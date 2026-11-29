package com.linlituan.saas.ranking;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.security.TenantContext;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/member/rankings")
@PreAuthorize("hasRole('MEMBER')")
public class MemberRankingController {
    private final RankingService service;

    public MemberRankingController(RankingService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<RankingDtos.Board> board(@RequestParam String type,
                                                @RequestParam(required = false) Integer days) {
        return ApiResponse.ok(service.board(TenantContext.require().tenantId(), type, days));
    }
}
