package com.linlituan.saas.product;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ProductDtos {
    private ProductDtos() {
    }

    public record CreateRequest(
            @NotBlank(message = "商品名称不能为空") String name,
            String description,
            String imageUrl,
            Long categoryId,
            String detailHtml,
            List<String> galleryImages,
            String unit,
            @NotNull(message = "请输入商品价格") @Positive(message = "商品价格必须大于 0") Long priceCent,
            @NotNull(message = "请输入原价") @Positive(message = "原价必须大于 0") Long originalPriceCent,
            @NotNull(message = "请输入库存") @Min(value = 0, message = "库存不能为负数") Integer stock,
            Boolean onSale,
            List<SpecRequest> specs,
            List<SkuRequest> skus
    ) {
    }

    public record UpdateRequest(
            String name,
            String description,
            String imageUrl,
            Long categoryId,
            String detailHtml,
            List<String> galleryImages,
            String unit,
            @Positive(message = "商品价格必须大于 0") Long priceCent,
            @Positive(message = "原价必须大于 0") Long originalPriceCent,
            Boolean onSale,
            List<SpecRequest> specs,
            List<SkuRequest> skus
    ) {
    }

    public record SpecRequest(@NotBlank(message = "规格名称不能为空") String name,
                              @NotNull(message = "规格值不能为空") List<@NotBlank String> values) {
    }

    public record SkuRequest(Long id, String skuCode, Map<String, String> specs,
                             @NotNull @Positive(message = "SKU 价格必须大于 0") Long priceCent,
                             @NotNull @Positive(message = "SKU 原价必须大于 0") Long originalPriceCent,
                             @NotNull @Min(value = 0, message = "SKU 库存不能为负数") Integer stock,
                             String imageUrl, Boolean enabled) {
    }

    public record SpecView(Long id, String name, List<String> values) {
    }

    public record SkuView(Long id, String skuCode, Map<String, String> specs, String specName,
                          Long priceCent, Long originalPriceCent, Integer stock, Integer sales,
                          String imageUrl, Boolean enabled) {
    }

    public record InventoryRequest(
            Long skuId,
            @NotNull(message = "请输入调整数量") Integer delta,
            @NotBlank(message = "请填写调整原因") String reason
    ) {
    }

    public record ProductView(Long id, String name, String description, String imageUrl,
                              Long categoryId, Long priceCent, Long originalPriceCent,
                              Integer stock, Integer sales, Boolean onSale, Instant createdAt,
                              String detailHtml, List<String> galleryImages, String unit,
                              List<SpecView> specs, List<SkuView> skus) {
    }

    public record AdjustmentView(Long id, Long productId, String productName, Integer beforeStock,
                                 Long skuId, String skuName, Integer delta, Integer afterStock,
                                 String reason, String actorName,
                                 java.time.Instant createdAt, java.time.Instant undoneAt,
                                 Long reversedAdjustmentId) {
    }
}

