package com.linlituan.saas.product;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

public final class ReviewDtos {
    private ReviewDtos() {
    }

    public record CreateRequest(Long orderItemId,
                                @Min(value = 1, message = "评分至少为 1") @Max(value = 5, message = "评分最多为 5") Integer rating,
                                @NotBlank(message = "请输入评价内容") String content,
                                List<String> images) {
    }

    public record ModerateRequest(String status) {
    }

    public record ReplyRequest(@NotBlank(message = "请输入回复内容") String content) {
    }

    public record View(Long id, Long memberId, Long orderId, Long orderItemId, Long productId, Long skuId,
                       Integer rating, String content, List<String> images, String status,
                       String merchantReply, Instant repliedAt, Instant createdAt) {
    }
}
