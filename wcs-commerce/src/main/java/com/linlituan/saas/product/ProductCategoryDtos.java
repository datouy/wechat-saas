package com.linlituan.saas.product;

import jakarta.validation.constraints.NotBlank;

import java.time.Instant;
import java.util.List;

public final class ProductCategoryDtos {
    private ProductCategoryDtos() {
    }

    public record Request(Long parentId, @NotBlank(message = "请输入分类名称") String name,
                          String imageUrl, Integer sortOrder, Boolean enabled) {
    }

    public record View(Long id, Long parentId, String name, String imageUrl,
                       Integer sortOrder, Boolean enabled, Instant createdAt, List<View> children) {
        public static View flat(ProductCategory category) {
            return new View(category.getId(), category.getParentId(), category.getName(),
                    category.getImageUrl(), category.getSortOrder(), category.getEnabled(),
                    category.getCreatedAt(), List.of());
        }
    }
}
