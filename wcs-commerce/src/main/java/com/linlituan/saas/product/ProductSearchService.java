package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.PageResponse;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProductSearchService {
    private final EntityManager entityManager;
    private final ProductService products;
    private final ProductCategoryService categories;

    public ProductSearchService(EntityManager entityManager, ProductService products,
                                ProductCategoryService categories) {
        this.entityManager = entityManager;
        this.products = products;
        this.categories = categories;
    }

    @SuppressWarnings("unchecked")
    public PageResponse<ProductDtos.ProductView> search(Long tenantId, String keyword, Long categoryId,
                                                        String sort, int page, int size,
                                                        boolean includeOffShelf, Boolean onSaleFilter,
                                                        boolean lowStock) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        Set<Long> categoryIds = categories.descendantIds(tenantId, categoryId, !includeOffShelf);
        if (categoryId != null && categoryIds.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "分类不存在");
        }

        StringBuilder from = new StringBuilder(" from saas_products p where p.tenant_id = :tenantId");
        if (!includeOffShelf) from.append(" and p.on_sale = true");
        if (onSaleFilter != null) from.append(" and p.on_sale = :onSaleFilter");
        if (lowStock) from.append(" and p.stock <= 10");
        if (!categoryIds.isEmpty()) from.append(" and p.category_id in (:categoryIds)");
        boolean mysql = isMysql();
        boolean fulltext = mysql && normalizedKeyword.codePointCount(0, normalizedKeyword.length()) >= 2;
        if (!normalizedKeyword.isBlank()) {
            if (fulltext) from.append(" and MATCH(p.search_text) AGAINST (:keyword IN NATURAL LANGUAGE MODE)");
            else from.append(" and lower(p.search_text) like :keywordLike");
        }

        String order = switch (sort == null ? "sales_desc" : sort) {
            case "price_asc" -> "p.price_cent asc, p.sales desc, p.created_at desc";
            case "price_desc" -> "p.price_cent desc, p.sales desc, p.created_at desc";
            case "newest" -> "p.created_at desc";
            case "relevance" -> fulltext
                    ? "MATCH(p.search_text) AGAINST (:keyword IN NATURAL LANGUAGE MODE) desc, p.sales desc"
                    : "p.sales desc, p.created_at desc";
            default -> "p.sales desc, p.created_at desc";
        };

        Query countQuery = entityManager.createNativeQuery("select count(*)" + from);
        Query dataQuery = entityManager.createNativeQuery("select p.*" + from + " order by " + order, Product.class);
        Map<String, Object> params = new HashMap<>();
        params.put("tenantId", tenantId);
        if (!categoryIds.isEmpty()) params.put("categoryIds", new ArrayList<>(categoryIds));
        if (onSaleFilter != null) params.put("onSaleFilter", onSaleFilter);
        if (!normalizedKeyword.isBlank()) {
            params.put(fulltext ? "keyword" : "keywordLike",
                    fulltext ? normalizedKeyword : "%" + normalizedKeyword.toLowerCase() + "%");
        }
        bind(countQuery, params);
        bind(dataQuery, params);
        long total = ((Number) countQuery.getSingleResult()).longValue();
        dataQuery.setFirstResult((safePage - 1) * safeSize);
        dataQuery.setMaxResults(safeSize);
        List<Product> rows = dataQuery.getResultList();
        List<ProductDtos.ProductView> views = rows.stream().map(products::summaryView).toList();
        int pages = (int) Math.ceil(total / (double) safeSize);
        return PageResponse.of(views, total, pages, safePage - 1, safeSize);
    }

    private void bind(Query query, Map<String, Object> params) {
        params.forEach(query::setParameter);
    }

    private boolean isMysql() {
        try {
            return entityManager.unwrap(org.hibernate.Session.class)
                    .doReturningWork(connection -> connection.getMetaData().getDatabaseProductName().toLowerCase())
                    .contains("mysql");
        } catch (Exception ex) {
            return false;
        }
    }
}
