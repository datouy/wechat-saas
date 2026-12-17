package com.linlituan.saas;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.community.Community;
import com.linlituan.saas.community.CommunityRepository;
import com.linlituan.saas.community.PickupPoint;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.inventory.InventoryLedgerRepository;
import com.linlituan.saas.inventory.OrderInventoryReservationRepository;
import com.linlituan.saas.inventory.Warehouse;
import com.linlituan.saas.inventory.WarehouseRepository;
import com.linlituan.saas.inventory.WarehouseStockRepository;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.*;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TransactionReliabilityIntegrationTest.GatewayConfig.class)
class TransactionReliabilityIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private CommunityRepository communities;
    @Autowired private PickupPointRepository pickupPoints;
    @Autowired private ProductRepository products;
    @Autowired private ProductSkuRepository skus;
    @Autowired private WarehouseRepository warehouses;
    @Autowired private WarehouseStockRepository stocks;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orders;
    @Autowired private OrderRefundRepository refunds;
    @Autowired private InventoryLedgerRepository ledgers;
    @Autowired private OrderInventoryReservationRepository reservations;
    @Autowired private ControllableRefundGateway gateway;

    @AfterEach void clear() { TenantContext.clear(); gateway.mode.set("SUCCESS"); gateway.calls.set(0); }

    @Test
    void warehouseInventoryStaysConsistentThroughCancelPayAndRefund() {
        Fixture fixture = fixture("inventory-flow", 10);
        Order cancelled = checkout(fixture, "cancel");
        assertStock(fixture, 10, 1, 9);
        orderService.cancel(fixture.tenant.getId(), cancelled.getId(), "取消");
        assertStock(fixture, 10, 0, 10);
        assertEquals("RESTORED", reservations.findByTenantIdAndOrderIdOrderByIdAsc(
                fixture.tenant.getId(), cancelled.getId()).get(0).getStatus());

        Order paid = checkout(fixture, "paid");
        orderService.pay(fixture.tenant.getId(), paid.getId());
        assertStock(fixture, 9, 0, 9);
        gateway.mode.set("PROCESSING");
        OrderRefund refund = orderService.refund(fixture.tenant.getId(), paid.getId(), null,
                "全额退款", "refund-full");
        assertEquals("PROCESSING", refund.getStatus());
        assertStock(fixture, 9, 0, 9);
        orderService.confirmRefund(fixture.tenant.getId(), refund.getRefundNo(), true);
        assertStock(fixture, 10, 0, 10);
        assertEquals(5, ledgers.findAll().stream().filter(row -> row.getTenantId().equals(fixture.tenant.getId())).count());
    }

    @Test
    void concurrentSameRefundKeySubmitsOnlyOnceAndBindsOriginalAmount() throws Exception {
        Fixture fixture = fixture("concurrent-refund", 10);
        Order paid = checkout(fixture, "concurrent");
        orderService.pay(fixture.tenant.getId(), paid.getId());
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Long> request = () -> {
            TenantContext.set(new TenantContext.Context(fixture.member.getId(), fixture.tenant.getId(),
                    fixture.member.getOpenid(), "MEMBER"));
            ready.countDown(); start.await(5, TimeUnit.SECONDS);
            return orderService.refund(fixture.tenant.getId(), paid.getId(), null, "并发退款", "same-refund-key").getId();
        };
        try {
            Future<Long> first = pool.submit(request); Future<Long> second = pool.submit(request);
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
            assertEquals(1, refunds.findByTenantIdAndOrderIdOrderByCreatedAtDesc(
                    fixture.tenant.getId(), paid.getId()).size());
            assertEquals(1, gateway.calls.get());
            ApiException error = assertThrows(ApiException.class, () -> orderService.refund(
                    fixture.tenant.getId(), paid.getId(), 1L, "不同金额", "same-refund-key"));
            assertEquals("IDEMPOTENCY_KEY_CONFLICT", error.getCode());
        } finally { pool.shutdownNow(); }
    }

    @Test
    void networkTimeoutIsUnknownAndDoesNotHoldTransaction() {
        Fixture fixture = fixture("timeout-refund", 10);
        Order paid = checkout(fixture, "timeout");
        orderService.pay(fixture.tenant.getId(), paid.getId());
        gateway.mode.set("TIMEOUT");
        OrderRefund refund = orderService.refund(fixture.tenant.getId(), paid.getId(), null, "超时", "timeout-key");
        assertEquals("PROCESSING", refund.getStatus());
        assertFalse(gateway.hadTransaction.get());
        assertEquals(5000L, orders.findById(paid.getId()).orElseThrow().getRefundProcessingAmountCent());
        assertEquals(0L, orders.findById(paid.getId()).orElseThrow().getRefundedAmountCent());
        orderService.confirmRefund(fixture.tenant.getId(), refund.getRefundNo(), true);
        assertStock(fixture, 10, 0, 10);
    }

    private Order checkout(Fixture fixture, String key) {
        TenantContext.set(new TenantContext.Context(fixture.member.getId(), fixture.tenant.getId(),
                fixture.member.getOpenid(), "MEMBER"));
        return orderService.createForMember(fixture.tenant.getId(), fixture.member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(
                        fixture.product.getId(), null, 1)), null, null, null,
                        "PICKUP", fixture.point.getId(), null, null), key);
    }

    private void assertStock(Fixture fixture, int physical, int locked, int available) {
        Warehouse warehouse = warehouses.findFirstByTenantIdAndEnabledTrueOrderByIsDefaultDescIdAsc(
                fixture.tenant.getId()).orElseThrow();
        var sku = skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(
                fixture.tenant.getId(), fixture.product.getId()).orElseThrow();
        var stock = stocks.findByTenantIdAndWarehouseIdAndSkuId(
                fixture.tenant.getId(), warehouse.getId(), sku.getId()).orElseThrow();
        assertEquals(physical, stock.getStock()); assertEquals(locked, stock.getLockedStock());
        assertEquals(available, sku.getStock());
        assertEquals(available, products.findById(fixture.product.getId()).orElseThrow().getStock());
    }

    private Fixture fixture(String code, int stock) {
        Tenant tenant = new Tenant(); tenant.setCode(code); tenant.setName(code); tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(86400)); tenants.saveAndFlush(tenant);
        Member member = new Member(); member.setTenantId(tenant.getId()); member.setOpenid(code + "-openid");
        member.setNickname("测试会员"); member.setPhone("13800000000"); member.setPoints(0L);
        member.setTotalSpentCent(0L); member.setOrderCount(0); members.saveAndFlush(member);
        Community community = new Community(); community.setTenantId(tenant.getId()); community.setName("社区");
        community.setAddress("地址"); community.setEnabled(true); communities.saveAndFlush(community);
        PickupPoint point = new PickupPoint(); point.setTenantId(tenant.getId()); point.setCommunityId(community.getId());
        point.setName("自提点"); point.setAddress("地址"); point.setEnabled(true); pickupPoints.saveAndFlush(point);
        Product product = new Product(); product.setTenantId(tenant.getId()); product.setName("仓库商品");
        product.setDescription("测试"); product.setPriceCent(5000L); product.setOriginalPriceCent(6000L);
        product.setStock(stock); product.setSales(0); product.setOnSale(true); products.saveAndFlush(product);
        return new Fixture(tenant, member, point, product);
    }

    private record Fixture(Tenant tenant, Member member, PickupPoint point, Product product) { }

    static class ControllableRefundGateway implements RefundGatewayPort {
        final AtomicInteger calls = new AtomicInteger();
        final java.util.concurrent.atomic.AtomicBoolean hadTransaction = new java.util.concurrent.atomic.AtomicBoolean();
        final java.util.concurrent.atomic.AtomicReference<String> mode = new java.util.concurrent.atomic.AtomicReference<>("SUCCESS");
        @Override public Result refund(Long tenantId, Order order, String refundNo, long amountCent, String reason) {
            calls.incrementAndGet(); hadTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
            if ("TIMEOUT".equals(mode.get())) throw new ApiException(
                    org.springframework.http.HttpStatus.GATEWAY_TIMEOUT, "WECHAT_TIMEOUT", "微信超时");
            return "PROCESSING".equals(mode.get()) ? Result.processing() : Result.success();
        }
    }

    @TestConfiguration static class GatewayConfig {
        @Bean @Primary ControllableRefundGateway controllableRefundGateway() { return new ControllableRefundGateway(); }
    }
}
