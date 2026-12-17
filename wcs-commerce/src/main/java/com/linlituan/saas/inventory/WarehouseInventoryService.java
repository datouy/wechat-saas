package com.linlituan.saas.inventory;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.product.ProductRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WarehouseInventoryService {
    private final WarehouseStockRepository stocks;
    private final InventoryLedgerRepository ledgers;
    private final ProductSkuRepository skus;
    private final ProductRepository products;

    public WarehouseInventoryService(WarehouseStockRepository stocks, InventoryLedgerRepository ledgers,
                                     ProductSkuRepository skus, ProductRepository products) {
        this.stocks = stocks; this.ledgers = ledgers; this.skus = skus; this.products = products;
    }

    public WarehouseStock lockOrInitialize(Long tenantId, Long warehouseId, ProductSku sku) {
        return stocks.findForUpdate(tenantId, warehouseId, sku.getId()).orElseGet(() -> {
            WarehouseStock created = new WarehouseStock();
            created.setTenantId(tenantId); created.setWarehouseId(warehouseId); created.setSkuId(sku.getId());
            // A missing row in an existing warehouse set means zero, not another full copy.
            created.setStock(stocks.findByTenantIdAndSkuId(tenantId, sku.getId()).isEmpty() ? sku.getStock() : 0);
            created.setLockedStock(0);
            return stocks.saveAndFlush(created);
        });
    }

    public WarehouseStock change(Long tenantId, Long warehouseId, ProductSku sku, int stockDelta,
                                 int lockedDelta, String operation, String referenceNo, String reason) {
        // Lock the SKU before its warehouse row so checkout and stocktaking use the same order.
        ProductSku lockedSku = skus.findForUpdate(sku.getId(), tenantId, sku.getProductId()).orElseThrow();
        WarehouseStock stock = lockOrInitialize(tenantId, warehouseId, sku);
        int before = stock.getStock();
        int beforeLocked = stock.getLockedStock();
        int after = before + stockDelta;
        int afterLocked = beforeLocked + lockedDelta;
        if (after < 0 || afterLocked < 0 || afterLocked > after) {
            throw new ApiException(HttpStatus.CONFLICT, "STOCK_SHORTAGE", "仓库可售库存不足: " + sku.getSpecName());
        }
        stock.setStock(after); stock.setLockedStock(afterLocked); stocks.save(stock);
        synchronizeTotalStock(tenantId, lockedSku);
        InventoryLedger entry = new InventoryLedger();
        entry.setTenantId(tenantId); entry.setWarehouseId(warehouseId); entry.setWarehouseStockId(stock.getId());
        entry.setProductId(sku.getProductId()); entry.setSkuId(sku.getId()); entry.setOperation(operation);
        entry.setReferenceNo(referenceNo); entry.setQuantity(Math.max(Math.abs(stockDelta), Math.abs(lockedDelta)));
        entry.setBeforeStock(before); entry.setAfterStock(after);
        entry.setBeforeLockedStock(beforeLocked); entry.setAfterLockedStock(afterLocked); entry.setReason(reason);
        ledgers.save(entry);
        return stock;
    }

    public void synchronizeTotalStock(Long tenantId, ProductSku sku) {
        int total = stocks.findByTenantIdAndSkuId(tenantId, sku.getId()).stream()
                .mapToInt(stock -> Math.max(0, stock.getStock() - stock.getLockedStock())).sum();
        skus.findForUpdate(sku.getId(), tenantId, sku.getProductId()).ifPresent(locked -> {
            locked.setStock(total); skus.save(locked);
        });
        products.findByIdAndTenantIdForUpdate(sku.getProductId(), tenantId).ifPresent(product -> {
            product.setStock(skus.findByTenantIdAndProductIdOrderByIdAsc(tenantId, product.getId()).stream()
                    .mapToInt(ProductSku::getStock).sum());
            products.save(product);
        });
    }
}
