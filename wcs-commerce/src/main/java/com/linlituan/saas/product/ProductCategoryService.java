package com.linlituan.saas.product;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProductCategoryService {
    private final ProductCategoryRepository categories;
    private final ProductRepository products;
    private final AuditService audit;

    public ProductCategoryService(ProductCategoryRepository categories, ProductRepository products,
                                  AuditService audit) {
        this.categories = categories;
        this.products = products;
        this.audit = audit;
    }

    public List<ProductCategoryDtos.View> tree(Long tenantId, boolean enabledOnly) {
        List<ProductCategory> rows = enabledOnly
                ? categories.findByTenantIdAndEnabledTrueOrderBySortOrderAscIdAsc(tenantId)
                : categories.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        Map<Long, List<ProductCategory>> byParent = new HashMap<>();
        for (ProductCategory row : rows) {
            byParent.computeIfAbsent(row.getParentId(), ignored -> new ArrayList<>()).add(row);
        }
        return build(byParent, null, enabledOnly, new HashSet<>());
    }

    public Set<Long> descendantIds(Long tenantId, Long categoryId, boolean enabledOnly) {
        Set<Long> ids = new HashSet<>();
        if (categoryId == null) return ids;
        List<ProductCategory> rows = enabledOnly
                ? categories.findByTenantIdAndEnabledTrueOrderBySortOrderAscIdAsc(tenantId)
                : categories.findByTenantIdOrderBySortOrderAscIdAsc(tenantId);
        Map<Long, List<ProductCategory>> byParent = new HashMap<>();
        for (ProductCategory row : rows) byParent.computeIfAbsent(row.getParentId(), k -> new ArrayList<>()).add(row);
        collect(categoryId, byParent, ids);
        return ids;
    }

    @Transactional
    public ProductCategoryDtos.View create(Long tenantId, ProductCategoryDtos.Request request) {
        ProductCategory parent = validateParent(tenantId, request.parentId(), null);
        ensureUnique(tenantId, request.parentId(), request.name(), null);
        ProductCategory category = new ProductCategory();
        category.setTenantId(tenantId);
        category.setParentId(parent == null ? null : parent.getId());
        category.setName(request.name().trim());
        category.setImageUrl(trim(request.imageUrl(), 500));
        category.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        category.setEnabled(request.enabled() == null || request.enabled());
        categories.save(category);
        audit.record("category.create", "product-category", String.valueOf(category.getId()),
                Map.of("name", category.getName(), "parentId", String.valueOf(category.getParentId())));
        return ProductCategoryDtos.View.flat(category);
    }

    @Transactional
    public ProductCategoryDtos.View update(Long tenantId, Long id, ProductCategoryDtos.Request request) {
        ProductCategory category = require(tenantId, id);
        validateParent(tenantId, request.parentId(), id);
        ensureUnique(tenantId, request.parentId(), request.name(), id);
        category.setParentId(request.parentId());
        category.setName(request.name().trim());
        category.setImageUrl(trim(request.imageUrl(), 500));
        if (request.sortOrder() != null) category.setSortOrder(request.sortOrder());
        if (request.enabled() != null) category.setEnabled(request.enabled());
        categories.save(category);
        audit.record("category.update", "product-category", String.valueOf(id),
                Map.of("name", category.getName(), "enabled", category.getEnabled()));
        return ProductCategoryDtos.View.flat(category);
    }

    @Transactional
    public void delete(Long tenantId, Long id) {
        ProductCategory category = require(tenantId, id);
        if (categories.existsByTenantIdAndParentId(tenantId, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_HAS_CHILDREN", "请先处理下级分类");
        }
        if (products.countByTenantIdAndCategoryId(tenantId, id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_IN_USE", "分类下仍有商品，不能删除");
        }
        categories.delete(category);
        audit.record("category.delete", "product-category", String.valueOf(id), Map.of("name", category.getName()));
    }

    private ProductCategory require(Long tenantId, Long id) {
        return categories.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "分类不存在"));
    }

    private ProductCategory validateParent(Long tenantId, Long parentId, Long currentId) {
        if (parentId == null) return null;
        if (parentId.equals(currentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATEGORY_CYCLE", "分类不能作为自己的上级");
        }
        ProductCategory parent = require(tenantId, parentId);
        if (currentId != null && descendantIds(tenantId, currentId, false).contains(parentId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATEGORY_CYCLE", "不能把下级分类设为上级");
        }
        return parent;
    }

    private void ensureUnique(Long tenantId, Long parentId, String name, Long currentId) {
        String value = name == null ? "" : name.trim();
        boolean exists = currentId == null
                ? categories.existsByTenantIdAndParentIdAndNameIgnoreCase(tenantId, parentId, value)
                : categories.existsByTenantIdAndParentIdAndNameIgnoreCaseAndIdNot(tenantId, parentId, value, currentId);
        if (exists) throw new ApiException(HttpStatus.CONFLICT, "CATEGORY_EXISTS", "同级分类名称已存在");
    }

    private List<ProductCategoryDtos.View> build(Map<Long, List<ProductCategory>> byParent, Long parentId,
                                                 boolean enabledOnly, Set<Long> visited) {
        List<ProductCategoryDtos.View> result = new ArrayList<>();
        for (ProductCategory category : byParent.getOrDefault(parentId, List.of())) {
            if (!visited.add(category.getId())) continue;
            List<ProductCategoryDtos.View> children = build(byParent, category.getId(), enabledOnly, visited);
            if (enabledOnly && !Boolean.TRUE.equals(category.getEnabled())) continue;
            result.add(new ProductCategoryDtos.View(category.getId(), category.getParentId(), category.getName(),
                    category.getImageUrl(), category.getSortOrder(), category.getEnabled(),
                    category.getCreatedAt(), children));
        }
        return result;
    }

    private void collect(Long id, Map<Long, List<ProductCategory>> byParent, Set<Long> ids) {
        if (!ids.add(id)) return;
        for (ProductCategory child : byParent.getOrDefault(id, List.of())) collect(child.getId(), byParent, ids);
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
