package com.linlituan.saas.product;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.inventory.TenantQuotaService;
import com.linlituan.saas.inventory.Warehouse;
import com.linlituan.saas.inventory.WarehouseInventoryService;
import com.linlituan.saas.inventory.WarehouseRepository;
import com.linlituan.saas.inventory.WarehouseStock;
import com.linlituan.saas.inventory.WarehouseStockRepository;
import com.linlituan.saas.inventory.TenantInventoryProvisioning;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProductService {
    private final ProductRepository products;
    private final ProductCategoryRepository categories;
    private final ProductSpecRepository specs;
    private final ProductSpecValueRepository specValues;
    private final ProductSkuRepository skus;
    private final InventoryAdjustmentRepository adjustments;
    private final ProductCategoryService categoryService;
    private final AuditService audit;
    private final ObjectMapper objectMapper;
    private final TenantQuotaService quotas;
    private final WarehouseRepository warehouses;
    private final WarehouseStockRepository warehouseStocks;
    private final WarehouseInventoryService warehouseInventory;
    private final TenantInventoryProvisioning inventoryProvisioning;

    public ProductService(ProductRepository products, ProductCategoryRepository categories,
                          ProductSpecRepository specs, ProductSpecValueRepository specValues,
                          ProductSkuRepository skus, InventoryAdjustmentRepository adjustments,
                          ProductCategoryService categoryService, AuditService audit,
                          ObjectMapper objectMapper, TenantQuotaService quotas,
                          WarehouseRepository warehouses, WarehouseStockRepository warehouseStocks,
                          WarehouseInventoryService warehouseInventory,
                          TenantInventoryProvisioning inventoryProvisioning) {
        this.products = products;
        this.categories = categories;
        this.specs = specs;
        this.specValues = specValues;
        this.skus = skus;
        this.adjustments = adjustments;
        this.categoryService = categoryService;
        this.audit = audit;
        this.objectMapper = objectMapper;
        this.quotas = quotas;
        this.warehouses = warehouses;
        this.warehouseStocks = warehouseStocks;
        this.warehouseInventory = warehouseInventory;
        this.inventoryProvisioning = inventoryProvisioning;
    }

    @Transactional
    public Product create(Long tenantId, ProductDtos.CreateRequest request) {
        quotas.assertProduct(tenantId);
        validateCategory(tenantId, request.categoryId());
        Product product = new Product();
        product.setTenantId(tenantId);
        product.setCategoryId(request.categoryId());
        product.setName(required(request.name(), "商品名称不能为空", 80));
        product.setDescription(trim(request.description(), 500));
        product.setImageUrl(trim(request.imageUrl(), 500));
        product.setDetailHtml(sanitizeHtml(request.detailHtml()));
        product.setGalleryJson(writeGallery(request.galleryImages()));
        product.setUnit(defaultUnit(request.unit()));
        product.setPriceCent(request.priceCent());
        product.setOriginalPriceCent(request.originalPriceCent());
        product.setStock(request.stock());
        product.setSales(0);
        product.setOnSale(request.onSale() == null || request.onSale());
        products.save(product);
        saveSpecsAndSkus(product, request.specs(), request.skus());
        refreshSearchText(product);
        products.save(product);
        audit.record("product.create", "product", String.valueOf(product.getId()),
                Map.of("name", product.getName(), "priceCent", product.getPriceCent(), "stock", product.getStock()));
        return product;
    }

    @Transactional
    public Product update(Long tenantId, Long id, ProductDtos.UpdateRequest request) {
        Product product = lockProduct(tenantId, id);
        if (request.categoryId() != null) {
            validateCategory(tenantId, request.categoryId());
            product.setCategoryId(request.categoryId());
        }
        if (request.name() != null) product.setName(required(request.name(), "商品名称不能为空", 80));
        if (request.description() != null) product.setDescription(trim(request.description(), 500));
        if (request.imageUrl() != null) product.setImageUrl(trim(request.imageUrl(), 500));
        if (request.detailHtml() != null) product.setDetailHtml(sanitizeHtml(request.detailHtml()));
        if (request.galleryImages() != null) product.setGalleryJson(writeGallery(request.galleryImages()));
        if (request.unit() != null) product.setUnit(defaultUnit(request.unit()));
        if (request.onSale() != null) product.setOnSale(request.onSale());
        if (request.specs() != null || request.skus() != null) {
            saveSpecsAndSkus(product, request.specs(), request.skus());
        } else {
            if (request.priceCent() != null) {
                product.setPriceCent(request.priceCent());
                ProductSku sku = defaultSku(product);
                sku.setPriceCent(request.priceCent());
                skus.save(sku);
            }
            if (request.originalPriceCent() != null) {
                product.setOriginalPriceCent(request.originalPriceCent());
                ProductSku sku = defaultSku(product);
                sku.setOriginalPriceCent(request.originalPriceCent());
                skus.save(sku);
            }
        }
        refreshSearchText(product);
        products.save(product);
        audit.record("product.update", "product", String.valueOf(id),
                Map.of("name", product.getName(), "priceCent", product.getPriceCent(), "onSale", product.getOnSale()));
        return product;
    }

    @Transactional
    public Product offShelf(Long tenantId, Long id) {
        Product product = lockProduct(tenantId, id);
        product.setOnSale(false);
        products.save(product);
        audit.record("product.off-shelf", "product", String.valueOf(id), Map.of("name", product.getName()));
        return product;
    }

    @Transactional
    public InventoryAdjustment adjustStock(Long tenantId, Long productId, ProductDtos.InventoryRequest request) {
        Product product = lockProduct(tenantId, productId);
        ProductSku sku = resolveSkuForUpdate(tenantId, productId, request.skuId());
        int delta = request.delta();
        if (delta == 0) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "库存调整数量不能为 0");
        Warehouse warehouse = defaultWarehouse(tenantId);
        int before = sku.getStock();
        WarehouseStock stock = warehouseInventory.change(tenantId, warehouse.getId(), sku,
                delta, 0, "ADJUST", "product-" + productId, request.reason().trim());
        int after = sku.getStock();

        TenantContext.Context context = TenantContext.require();
        InventoryAdjustment record = new InventoryAdjustment();
        record.setTenantId(tenantId);
        record.setProductId(product.getId());
        record.setProductName(product.getName());
        record.setSkuId(sku.getId());
        record.setSkuName(sku.getSpecName());
        record.setBeforeStock(before);
        record.setDelta(delta);
        record.setAfterStock(after);
        record.setReason(request.reason().trim());
        record.setActorId(context.userId());
        record.setActorName(context.username());
        adjustments.save(record);
        audit.record("inventory.adjust", "product", String.valueOf(productId),
                Map.of("skuId", sku.getId(), "before", before, "delta", delta, "after", after,
                        "reason", record.getReason()));
        return record;
    }

    @Transactional
    public InventoryAdjustment undo(Long tenantId, Long adjustmentId) {
        InventoryAdjustment original = adjustments.findByIdAndTenantIdForUpdate(adjustmentId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "库存调整记录不存在"));
        if (original.getUndoneAt() != null || original.getReversedAdjustmentId() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_UNDONE", "该库存调整已经撤销");
        }
        Product product = lockProduct(tenantId, original.getProductId());
        ProductSku sku = original.getSkuId() == null
                ? resolveSkuForUpdate(tenantId, product.getId(), null)
                : skus.findForUpdate(original.getSkuId(), tenantId, product.getId())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND", "SKU 不存在"));
        Warehouse warehouse = defaultWarehouse(tenantId);
        int before = sku.getStock();
        warehouseInventory.change(tenantId, warehouse.getId(), sku, -original.getDelta(), 0,
                "ADJUST_REVERSE", "adjustment-" + adjustmentId, "撤销库存调整");
        int after = sku.getStock();
        original.setUndoneAt(java.time.Instant.now());
        adjustments.save(original);

        TenantContext.Context context = TenantContext.require();
        InventoryAdjustment reversal = new InventoryAdjustment();
        reversal.setTenantId(tenantId);
        reversal.setProductId(product.getId());
        reversal.setProductName(product.getName());
        reversal.setSkuId(sku.getId());
        reversal.setSkuName(sku.getSpecName());
        reversal.setBeforeStock(before);
        reversal.setDelta(-original.getDelta());
        reversal.setAfterStock(after);
        reversal.setReason("撤销库存调整：" + original.getReason());
        reversal.setActorId(context.userId());
        reversal.setActorName(context.username());
        reversal.setReversedAdjustmentId(original.getId());
        adjustments.save(reversal);
        original.setReversedAdjustmentId(reversal.getId());
        adjustments.save(original);
        audit.record("inventory.adjust-undo", "product", String.valueOf(product.getId()),
                Map.of("adjustmentId", adjustmentId, "reversalId", reversal.getId(), "after", after));
        return reversal;
    }

    public List<InventoryAdjustment> listAdjustments(Long tenantId, Long productId) {
        products.findByIdAndTenantId(productId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
        return adjustments.findTop50ByTenantIdAndProductIdOrderByCreatedAtDesc(tenantId, productId);
    }

    public ProductDtos.ProductView detailView(Product product) {
        return toView(product, true);
    }

    public Product require(Long tenantId, Long id) {
        return products.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
    }

    public Product requireOnSale(Long tenantId, Long id) {
        return products.findByIdAndTenantIdAndOnSaleTrue(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在或已下架"));
    }

    public ProductDtos.ProductView summaryView(Product product) {
        return toView(product, false);
    }

    public ProductDtos.ProductView toView(Product product, boolean includeSkuDetail) {
        List<String> gallery = readGallery(product.getGalleryJson());
        List<ProductDtos.SpecView> specViews = List.of();
        List<ProductDtos.SkuView> skuViews = List.of();
        if (includeSkuDetail) {
            List<ProductSpec> specRows = specs.findByTenantIdAndProductIdOrderBySortOrderAscIdAsc(
                    product.getTenantId(), product.getId());
            List<ProductSpecValue> valueRows = specValues.findByTenantIdAndProductIdOrderBySortOrderAscIdAsc(
                    product.getTenantId(), product.getId());
            Map<Long, List<String>> valuesBySpec = new HashMap<>();
            for (ProductSpecValue value : valueRows) {
                valuesBySpec.computeIfAbsent(value.getSpecId(), ignored -> new ArrayList<>()).add(value.getValue());
            }
            specViews = specRows.stream().map(spec -> new ProductDtos.SpecView(spec.getId(), spec.getName(),
                    valuesBySpec.getOrDefault(spec.getId(), List.of()))).toList();
            skuViews = skus.findByTenantIdAndProductIdOrderByIdAsc(product.getTenantId(), product.getId()).stream()
                    .map(this::skuView).toList();
        }
        return new ProductDtos.ProductView(product.getId(), product.getName(), product.getDescription(),
                product.getImageUrl(), product.getCategoryId(), product.getPriceCent(), product.getOriginalPriceCent(),
                product.getStock(), product.getSales(), product.getOnSale(), product.getCreatedAt(),
                product.getDetailHtml(), gallery, product.getUnit(), specViews, skuViews);
    }

    private ProductDtos.SkuView skuView(ProductSku sku) {
        return new ProductDtos.SkuView(sku.getId(), sku.getSkuCode(), readSpecMap(sku.getSpecJson()),
                sku.getSpecName(), sku.getPriceCent(), sku.getOriginalPriceCent(), sku.getStock(),
                sku.getSales(), sku.getImageUrl(), sku.getEnabled());
    }

    private void saveSpecsAndSkus(Product product, List<ProductDtos.SpecRequest> specRequests,
                                  List<ProductDtos.SkuRequest> skuRequests) {
        List<ProductDtos.SpecRequest> normalizedSpecs = normalizeSpecs(specRequests);
        if (specRequests != null) {
            specValues.deleteByTenantIdAndProductId(product.getTenantId(), product.getId());
            specs.deleteByTenantIdAndProductId(product.getTenantId(), product.getId());
            for (int i = 0; i < normalizedSpecs.size(); i++) {
                ProductDtos.SpecRequest item = normalizedSpecs.get(i);
                ProductSpec spec = new ProductSpec();
                spec.setTenantId(product.getTenantId());
                spec.setProductId(product.getId());
                spec.setName(item.name().trim());
                spec.setSortOrder(i);
                specs.save(spec);
                for (int j = 0; j < item.values().size(); j++) {
                    ProductSpecValue value = new ProductSpecValue();
                    value.setTenantId(product.getTenantId());
                    value.setProductId(product.getId());
                    value.setSpecId(spec.getId());
                    value.setValue(item.values().get(j).trim());
                    value.setSortOrder(j);
                    specValues.save(value);
                }
            }
        }

        Map<Long, ProductSku> existing = new HashMap<>();
        for (ProductSku sku : skus.findByTenantIdAndProductIdOrderByIdAsc(product.getTenantId(), product.getId())) {
            existing.put(sku.getId(), sku);
        }
        List<ProductDtos.SkuRequest> requests = skuRequests == null || skuRequests.isEmpty()
                ? defaultSkuRequests(product) : skuRequests;
        Set<Long> kept = new HashSet<>();
        for (int i = 0; i < requests.size(); i++) {
            ProductDtos.SkuRequest request = requests.get(i);
            validateSkuSpecs(normalizedSpecs, request.specs());
            ProductSku sku = request.id() == null ? null : existing.get(request.id());
            if (sku == null) sku = new ProductSku();
            sku.setTenantId(product.getTenantId());
            sku.setProductId(product.getId());
            String code = request.skuCode() == null || request.skuCode().isBlank()
                    ? generatedSkuCode(product, i) : request.skuCode().trim();
            ProductSku duplicate = skus.findByTenantIdAndSkuCode(product.getTenantId(), code).orElse(null);
            if (duplicate != null && !duplicate.getId().equals(sku.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "SKU_CODE_EXISTS", "SKU 编码已存在");
            }
            sku.setSkuCode(code);
            Map<String, String> values = request.specs() == null ? Map.of() : new LinkedHashMap<>(request.specs());
            sku.setSpecJson(write(values));
            sku.setSpecName(values.isEmpty() ? "默认规格" : String.join(" / ", values.values()));
            sku.setPriceCent(request.priceCent());
            sku.setOriginalPriceCent(request.originalPriceCent());
            if (sku.getId() == null) {
                sku.setSales(0);
                sku.setStock(0);
            }
            sku.setImageUrl(trim(request.imageUrl(), 500));
            sku.setEnabled(request.enabled() == null || request.enabled());
            skus.save(sku);
            // The stock field is a total across warehouses. Only adjust the default
            // warehouse for this legacy product form; never copy it to every warehouse.
            boolean hasWarehouseStock = !warehouseStocks.findByTenantIdAndSkuId(
                    product.getTenantId(), sku.getId()).isEmpty();
            int currentTotal = sku.getStock();
            int delta = request.stock() - currentTotal;
            if (delta != 0 || !hasWarehouseStock) {
                Warehouse warehouse = defaultWarehouse(product.getTenantId());
                warehouseInventory.change(product.getTenantId(), warehouse.getId(), sku, delta, 0,
                        "ADJUST", "product-sku-" + sku.getId(), "商品编辑默认仓库存");
            }
            kept.add(sku.getId());
        }
        for (ProductSku old : existing.values()) {
            if (!kept.contains(old.getId())) {
                old.setEnabled(false);
                skus.save(old);
            }
        }
        List<ProductSku> active = skus.findByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(
                product.getTenantId(), product.getId());
        if (active.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SKU_REQUIRED", "至少需要一个启用的 SKU");
        }
        long minPrice = active.stream().mapToLong(ProductSku::getPriceCent).min().orElse(product.getPriceCent());
        long minOriginal = active.stream().mapToLong(ProductSku::getOriginalPriceCent).min().orElse(product.getOriginalPriceCent());
        int stock = active.stream().mapToInt(ProductSku::getStock).sum();
        int sales = active.stream().mapToInt(ProductSku::getSales).sum();
        product.setPriceCent(minPrice);
        product.setOriginalPriceCent(minOriginal);
        product.setStock(stock);
        product.setSales(sales);
    }

    private Warehouse defaultWarehouse(Long tenantId) {
        return inventoryProvisioning.requireDefault(tenantId);
    }

    private List<ProductDtos.SpecRequest> normalizeSpecs(List<ProductDtos.SpecRequest> requests) {
        if (requests == null) return List.of();
        Set<String> names = new HashSet<>();
        List<ProductDtos.SpecRequest> result = new ArrayList<>();
        for (ProductDtos.SpecRequest request : requests) {
            String name = required(request.name(), "规格名称不能为空", 40);
            if (!names.add(name)) throw new ApiException(HttpStatus.BAD_REQUEST, "SPEC_DUPLICATE", "规格名称不能重复");
            List<String> values = request.values() == null ? List.of() : request.values().stream()
                    .filter(value -> value != null && !value.isBlank()).map(String::trim).distinct().toList();
            if (values.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "SPEC_VALUES", "规格值不能为空");
            result.add(new ProductDtos.SpecRequest(name, values));
        }
        return result;
    }

    private void validateSkuSpecs(List<ProductDtos.SpecRequest> specs, Map<String, String> values) {
        Map<String, String> actual = values == null ? Map.of() : values;
        if (actual.size() != specs.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SKU_SPEC_MISMATCH", "SKU 规格与商品规格不一致");
        }
        for (ProductDtos.SpecRequest spec : specs) {
            String value = actual.get(spec.name());
            if (value == null || !spec.values().contains(value)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SKU_SPEC_MISMATCH", "SKU 规格值无效: " + spec.name());
            }
        }
    }

    private List<ProductDtos.SkuRequest> defaultSkuRequests(Product product) {
        return List.of(new ProductDtos.SkuRequest(null, "DEFAULT-" + product.getId(), Map.of(),
                product.getPriceCent(), product.getOriginalPriceCent(), product.getStock(),
                product.getImageUrl(), true));
    }

    private ProductSku defaultSku(Product product) {
        return skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(
                        product.getTenantId(), product.getId())
                .orElseGet(() -> {
                    ProductSku created = new ProductSku();
                    created.setTenantId(product.getTenantId());
                    created.setProductId(product.getId());
                    created.setSkuCode("DEFAULT-" + product.getId());
                    created.setSpecJson("{}");
                    created.setSpecName("默认规格");
                    created.setPriceCent(product.getPriceCent());
                    created.setOriginalPriceCent(product.getOriginalPriceCent());
                    created.setStock(product.getStock());
                    created.setSales(product.getSales());
                    created.setImageUrl(product.getImageUrl());
                    created.setEnabled(true);
                    return skus.save(created);
                });
    }

    private ProductSku resolveSkuForUpdate(Long tenantId, Long productId, Long skuId) {
        return skuId == null
                ? skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(tenantId, productId)
                        .map(sku -> skus.findForUpdate(sku.getId(), tenantId, productId).orElseThrow())
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND", "SKU 不存在"))
                : skus.findForUpdate(skuId, tenantId, productId)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND", "SKU 不存在"));
    }

    private void refreshSearchText(Product product) {
        StringBuilder text = new StringBuilder();
        text.append(product.getName()).append(' ').append(product.getDescription() == null ? "" : product.getDescription());
        if (product.getCategoryId() != null) {
            categories.findByIdAndTenantId(product.getCategoryId(), product.getTenantId())
                    .ifPresent(category -> text.append(' ').append(category.getName()));
        }
        for (ProductSpec spec : specs.findByTenantIdAndProductIdOrderBySortOrderAscIdAsc(
                product.getTenantId(), product.getId())) text.append(' ').append(spec.getName());
        for (ProductSpecValue value : specValues.findByTenantIdAndProductIdOrderBySortOrderAscIdAsc(
                product.getTenantId(), product.getId())) text.append(' ').append(value.getValue());
        String normalized = text.toString().replaceAll("\\s+", " ").trim().toLowerCase();
        product.setSearchText(normalized.substring(0, Math.min(1000, normalized.length())));
    }

    private void validateCategory(Long tenantId, Long categoryId) {
        if (categoryId != null && categories.findByIdAndTenantId(categoryId, tenantId)
                .filter(category -> Boolean.TRUE.equals(category.getEnabled())).isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATEGORY_INVALID", "商品分类不存在或已停用");
        }
    }

    private Product lockProduct(Long tenantId, Long id) {
        return products.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
    }

    private String sanitizeHtml(String html) {
        if (html == null || html.isBlank()) return null;
        Safelist safelist = Safelist.relaxed().addTags("h1", "h2", "h3", "section", "video", "source")
                .addAttributes("video", "src", "poster", "controls")
                .addAttributes("source", "src", "type")
                .addProtocols("img", "src", "http", "https")
                .addProtocols("a", "href", "http", "https")
                .addProtocols("video", "src", "http", "https")
                .addProtocols("source", "src", "http", "https");
        return Jsoup.clean(html, safelist);
    }

    private String writeGallery(List<String> images) {
        List<String> clean = images == null ? List.of() : images.stream()
                .filter(value -> value != null && !value.isBlank()).map(String::trim).distinct().toList();
        return write(clean);
    }

    private List<String> readGallery(String json) {
        try {
            if (json == null || json.isBlank()) return List.of();
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) { return List.of(); }
    }

    private Map<String, String> readSpecMap(String json) {
        try {
            if (json == null || json.isBlank()) return Map.of();
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) { return Map.of(); }
    }

    private String write(Object value) {
        try { return objectMapper.writeValueAsString(value); }
        catch (Exception ex) { throw new IllegalStateException(ex); }
    }

    private String generatedSkuCode(Product product, int index) {
        return "P" + product.getId() + "-" + String.format("%03d", index + 1);
    }

    private String required(String value, String message, int max) {
        if (value == null || value.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", message);
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    private String defaultUnit(String value) {
        return value == null || value.isBlank() ? "件" : value.trim().substring(0, Math.min(24, value.trim().length()));
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
