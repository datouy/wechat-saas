package com.linlituan.saas.ranking;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

public final class RankingDtos {
    private RankingDtos() {
    }

    public record ConfigView(Long id, String rankingType, String title, Integer periodDays,
                             Integer limitSize, Boolean enabled, Instant updatedAt) {
        public static ConfigView from(RankingConfig config) {
            return new ConfigView(config.getId(), config.getRankingType(), config.getTitle(),
                    config.getPeriodDays(), config.getLimitSize(), config.getEnabled(), config.getUpdatedAt());
        }
    }

    public record ConfigUpdate(@NotBlank(message = "请输入榜单标题") String title,
                               @Min(value = 1, message = "统计周期至少 1 天") Integer periodDays,
                               @Min(value = 1, message = "榜单数量至少 1") Integer limitSize,
                               Boolean enabled) {
    }

    public record Entry(Integer rank, Long subjectId, String name, Long valueCent,
                        Long secondaryValue, String unit) {
    }

    public record Board(String rankingType, String title, Integer periodDays, Integer limitSize,
                        Instant generatedAt, List<Entry> entries) {
    }
}
