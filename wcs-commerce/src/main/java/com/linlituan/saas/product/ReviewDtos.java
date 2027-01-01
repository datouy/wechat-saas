package com.linlituan.saas.product;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class ReviewDtos {
    private ReviewDtos() {
    }

    public record CreateRequest(@NotNull(message = "请选择要评价的订单商品") Long orderItemId,
                                @NotNull(message = "请选择评分") @Min(value = 1, message = "评分至少为 1") @Max(value = 5, message = "评分最多为 5") Integer rating,
                                @NotBlank(message = "请输入评价内容") @Size(max = 1000, message = "评价内容不能超过 1000 个字符") String content,
                                List<String> images) {
    }

    public record ModerateRequest(String status) {
    }

    public record ReplyRequest(@NotBlank(message = "请输入回复内容") @Size(max = 500, message = "回复内容不能超过 500 个字符") String content) {
    }

    public record View(Long id, Long memberId, Long orderId, Long orderItemId, Long productId, Long skuId,
                       Integer rating, String content, List<String> images, String status,
                       String merchantReply, Instant repliedAt, Instant createdAt) {
    }
}
