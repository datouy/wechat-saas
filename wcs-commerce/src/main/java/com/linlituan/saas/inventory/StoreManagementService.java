package com.linlituan.saas.inventory;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.tenant.Store;
import com.linlituan.saas.tenant.StoreRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class StoreManagementService {
    private final StoreRepository stores;
    private final WarehouseRepository warehouses;
    private final WarehouseStockRepository stocks;
    private final ProductSkuRepository skus;
    private final TenantQuotaService quotas;

    public StoreManagementService(StoreRepository stores, WarehouseRepository warehouses,
                                  WarehouseStockRepository stocks, ProductSkuRepository skus,
                                  TenantQuotaService quotas) {
        this.stores = stores;
        this.warehouses = warehouses;
        this.stocks = stocks;
        this.skus = skus;
        this.quotas = quotas;
    }

    public List<StoreView> stores(Long tenantId) {
        return stores.findByTenantIdOrderByIsDefaultDescCreatedAtAsc(tenantId).stream()
                .map(StoreView::from).toList();
    }

    @Transactional
    public StoreView saveStore(Long tenantId, Long id, StoreRequest request) {
        if (request == null || blank(request.code()) || blank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STORE_REQUIRED", "请填写门店编码和名称");
        }
        Store store = id == null ? new Store() : stores.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "STORE_NOT_FOUND", "门店不存在"));
        if (id == null) quotas.assertStore(tenantId);
        String code = request.code().trim().toUpperCase();
        stores.findByTenantIdAndCode(tenantId, code)
                .filter(item -> !item.getId().equals(store.getId()))
                .ifPresent(item -> { throw new ApiException(HttpStatus.CONFLICT, "STORE_CODE", "门店编码已存在"); });
        store.setTenantId(tenantId);
        store.setCode(code);
        store.setName(request.name().trim());
        store.setAddress(trim(request.address(), 255));
        store.setPhone(trim(request.phone(), 32));
        store.setEnabled(request.enabled() == null || request.enabled());
        store.setIsDefault(Boolean.TRUE.equals(request.isDefault()));
        stores.save(store);
        if (store.getIsDefault()) {
            stores.findByTenantIdOrderByIsDefaultDescCreatedAtAsc(tenantId).stream()
                    .filter(item -> !item.getId().equals(store.getId()) && Boolean.TRUE.equals(item.getIsDefault()))
                    .forEach(item -> { item.setIsDefault(false); stores.save(item); });
        }
        return StoreView.from(store);
    }

    public List<WarehouseView> warehouses(Long tenantId, Long storeId) {
        List<Warehouse> rows = storeId == null
                ? warehouses.findByTenantIdOrderByIsDefaultDescCreatedAtAsc(tenantId)
                : warehouses.findByTenantIdAndStoreIdOrderByIsDefaultDescCreatedAtAsc(tenantId, storeId);
        return rows.stream().map(WarehouseView::from).toList();
    }

    @Transactional
    public WarehouseView saveWarehouse(Long tenantId, Long id, WarehouseRequest request) {
        if (request == null || request.storeId() == null || blank(request.code()) || blank(request.name())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "WAREHOUSE_REQUIRED", "请填写门店、仓库编码和名称");
        }
        stores.findByIdAndTenantId(request.storeId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "STORE_NOT_FOUND", "门店不存在"));
        Warehouse warehouse = id == null ? new Warehouse() : warehouses.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND", "仓库不存在"));
        warehouse.setTenantId(tenantId);
        warehouse.setStoreId(request.storeId());
        warehouse.setCode(request.code().trim().toUpperCase());
        warehouse.setName(request.name().trim());
        warehouse.setAddress(trim(request.address(), 255));
        warehouse.setEnabled(request.enabled() == null || request.enabled());
        warehouse.setIsDefault(Boolean.TRUE.equals(request.isDefault()));
        warehouses.save(warehouse);
        return WarehouseView.from(warehouse);
    }

    public List<StockView> warehouseStocks(Long tenantId, Long warehouseId) {
        warehouses.findByIdAndTenantId(warehouseId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND", "仓库不存在"));
        return stocks.findByTenantIdAndWarehouseIdOrderBySkuIdAsc(tenantId, warehouseId).stream()
                .map(stock -> {
                    ProductSku sku = skus.findById(stock.getSkuId()).orElse(null);
                    return new StockView(stock.getId(), stock.getSkuId(),
                            sku == null ? "SKU-" + stock.getSkuId() : sku.getSpecName(),
                            stock.getStock(), stock.getLockedStock(), stock.getUpdatedAt());
                }).toList();
    }

    @Transactional
    public StockView setStock(Long tenantId, Long warehouseId, StockRequest request) {
        if (request == null || request.skuId() == null || request.stock() == null || request.stock() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "STOCK_INVALID", "请选择 SKU 并填写非负库存");
        }
        Warehouse warehouse = warehouses.findByIdAndTenantId(warehouseId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND", "仓库不存在"));
        ProductSku sku = skus.findByIdAndTenantIdAndProductId(request.skuId(), tenantId,
                        request.productId() == null ? skus.findById(request.skuId()).map(ProductSku::getProductId).orElse(-1L)
                                : request.productId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SKU_NOT_FOUND", "商品规格不存在"));
        WarehouseStock stock = stocks.findForUpdate(tenantId, warehouse.getId(), sku.getId())
                .orElseGet(() -> {
                    WarehouseStock created = new WarehouseStock();
                    created.setTenantId(tenantId);
                    created.setWarehouseId(warehouse.getId());
                    created.setSkuId(sku.getId());
                    return created;
                });
        stock.setStock(request.stock());
        stock.setLockedStock(Math.min(request.stock(), stock.getLockedStock() == null ? 0 : stock.getLockedStock()));
        stock = stocks.saveAndFlush(stock);
        return new StockView(stock.getId(), sku.getId(), sku.getSpecName(), stock.getStock(),
                stock.getLockedStock(), stock.getUpdatedAt());
    }

    public TenantQuotaService.UsageView usage(Long tenantId) {
        return quotas.usage(tenantId);
    }

    public Long warehouseStoreId(Long tenantId, Long warehouseId) {
        return warehouses.findByIdAndTenantId(warehouseId, tenantId)
                .map(Warehouse::getStoreId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND", "仓库不存在"));
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private String trim(String value, int max) {
        if (blank(value)) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }

    public record StoreRequest(String code, String name, String address, String phone,
                               Boolean enabled, Boolean isDefault) { }
    public record WarehouseRequest(Long storeId, String code, String name, String address,
                                   Boolean enabled, Boolean isDefault) { }
    public record StockRequest(Long skuId, Long productId, Integer stock) { }
    public record StoreView(Long id, String code, String name, String address, String phone,
                            Boolean enabled, Boolean isDefault) {
        static StoreView from(Store store) {
            return new StoreView(store.getId(), store.getCode(), store.getName(), store.getAddress(),
                    store.getPhone(), store.getEnabled(), store.getIsDefault());
        }
    }
    public record WarehouseView(Long id, Long storeId, String code, String name, String address,
                                Boolean enabled, Boolean isDefault) {
        static WarehouseView from(Warehouse warehouse) {
            return new WarehouseView(warehouse.getId(), warehouse.getStoreId(), warehouse.getCode(),
                    warehouse.getName(), warehouse.getAddress(), warehouse.getEnabled(), warehouse.getIsDefault());
        }
    }
    public record StockView(Long id, Long skuId, String skuName, Integer stock,
                            Integer lockedStock, Instant updatedAt) { }
}
