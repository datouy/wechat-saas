package com.linlituan.saas.groupbuy;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.util.List;

public final class GroupBuyDtos {
    private GroupBuyDtos() {
    }

    public record CreateRequest(
            @NotBlank(message = "团购标题不能为空") String title,
            @NotNull(message = "请选择商品") Long productId,
            Long skuId,
            String description,
            String coverImageUrl,
            @NotNull @Positive(message = "团购价必须大于 0") Long groupPriceCent,
            @Min(value = 2, message = "成团人数至少为 2") Integer minParticipants,
            @Min(value = 2, message = "人数上限至少为 2") Integer maxParticipants,
            @Min(value = 1, message = "每人限购至少为 1") Integer maxPerMember,
            @Min(value = 1, message = "团次有效期至少 1 分钟") Integer sessionExpireMinutes,
            Instant endAt
    ) {
    }

    public record UpdateRequest(String title, Instant endAt, Integer extendHours, Integer maxParticipants) {
    }

    public record View(Long id, Long productId, Long skuId, String productName, String skuName, String title,
                       String description, String coverImageUrl,
                       Long groupPriceCent, Integer minParticipants, Integer maxParticipants,
                       Integer maxPerMember, Integer sessionExpireMinutes,
                       String status, Instant startAt, Instant endAt, Instant successAt,
                       long participantCount, long remaining, Instant createdAt, List<SessionView> sessions) {
    }

    public record SessionView(Long id, Long activityId, String activityTitle, Long productId, Long skuId,
                              String inviteCode, Long leaderMemberId, String leaderName, String status,
                              Integer requiredParticipants, Integer maxParticipants, long paidCount,
                              long pendingCount, long remaining, Instant endAt, Instant successAt,
                              Instant createdAt, Long currentMemberId, String currentMemberStatus,
                              Long currentOrderId) {
    }
}

