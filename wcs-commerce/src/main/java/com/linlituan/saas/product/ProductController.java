package com.linlituan.saas.product;

import com.linlituan.saas.common.ApiResponse;
import com.linlituan.saas.common.PageResponse;
import com.linlituan.saas.security.TenantContext;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;

import java.util.List;

@RestController
@RequestMapping("/api/admin/products")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@com.linlituan.saas.common.RequirePermission("product.manage")
public class ProductController {
    private final ProductService service;
    private final ProductSearchService search;
    private final ProductCsvImportService imports;

    public ProductController(ProductService service, ProductSearchService search, ProductCsvImportService imports) {
        this.service = service;
        this.search = search;
        this.imports = imports;
    }

    @GetMapping
    public ApiResponse<PageResponse<ProductDtos.ProductView>> list(@RequestParam(required = false) String keyword,
                                                           @RequestParam(defaultValue = "1") int page,
                                                           @RequestParam(required = false) Long categoryId,
                                                           @RequestParam(defaultValue = "sales_desc") String sort,
                                                           @RequestParam(required = false) Boolean onSale,
                                                           @RequestParam(defaultValue = "false") boolean lowStock,
                                                           @RequestParam(defaultValue = "20") int size) {
        Long tenantId = TenantContext.require().tenantId();
        return ApiResponse.ok(search.search(tenantId, keyword, categoryId, sort, page, size,
                true, onSale, lowStock));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductDtos.ProductView> detail(@PathVariable Long id) {
        Long tenantId = TenantContext.require().tenantId();
        return ApiResponse.ok(service.detailView(service.require(tenantId, id)));
    }

    @GetMapping("/import-template")
    public ResponseEntity<byte[]> importTemplate() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=products-import-template.csv")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(imports.template());
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ProductCsvImportService.ImportResult> importCsv(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "true") boolean dryRun) {
        return ApiResponse.ok(imports.importCsv(TenantContext.require().tenantId(), file, dryRun));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProductDtos.ProductView> create(@Valid @RequestBody ProductDtos.CreateRequest request) {
        return ApiResponse.ok(service.detailView(service.create(TenantContext.require().tenantId(), request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProductDtos.ProductView> update(@PathVariable Long id,
                                                       @Valid @RequestBody ProductDtos.UpdateRequest request) {
        return ApiResponse.ok(service.detailView(service.update(TenantContext.require().tenantId(), id, request)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProductDtos.ProductView> delete(@PathVariable Long id) {
        return ApiResponse.ok(service.detailView(service.offShelf(TenantContext.require().tenantId(), id)));
    }

    @GetMapping("/{id}/inventory-adjustments")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<List<ProductDtos.AdjustmentView>> adjustments(@PathVariable Long id) {
        return ApiResponse.ok(service.listAdjustments(TenantContext.require().tenantId(), id).stream().map(this::toAdjustment).toList());
    }

    @PostMapping("/{id}/inventory-adjustments")
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    public ApiResponse<ProductDtos.AdjustmentView> adjust(@PathVariable Long id,
                                                          @Valid @RequestBody ProductDtos.InventoryRequest request) {
        return ApiResponse.ok(toAdjustment(service.adjustStock(TenantContext.require().tenantId(), id, request)));
    }

    private ProductDtos.AdjustmentView toAdjustment(InventoryAdjustment item) {
        return new ProductDtos.AdjustmentView(item.getId(), item.getProductId(), item.getProductName(),
                item.getBeforeStock(), item.getSkuId(), item.getSkuName(), item.getDelta(), item.getAfterStock(),
                item.getReason(), item.getActorName(),
                item.getCreatedAt(), item.getUndoneAt(), item.getReversedAdjustmentId());
    }
}

