package com.linlituan.saas;

import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.community.Community;
import com.linlituan.saas.community.CommunityRepository;
import com.linlituan.saas.community.PickupPoint;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.MemberOrderDtos;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wechat_saas_concurrent_checkout_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "app.seed.enabled=false"
})
@ActiveProfiles("test")
class ConcurrentCheckoutIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private CommunityRepository communities;
    @Autowired private PickupPointRepository pickupPoints;
    @Autowired private ProductRepository products;
    @Autowired private OrderRepository orders;
    @Autowired private OrderService orderService;

    @Test
    void concurrentOrdersCannotOversellTheLastItem() throws Exception {
        Tenant tenant = new Tenant();
        tenant.setCode("concurrent-checkout-tenant");
        tenant.setName("并发下单租户");
        tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(3600));
        tenants.saveAndFlush(tenant);
        Member memberA = member(tenant, "concurrent-openid-a");
        Member memberB = member(tenant, "concurrent-openid-b");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        var successes = new java.util.concurrent.atomic.AtomicInteger();
        var failures = new java.util.concurrent.atomic.AtomicInteger();
        var pool = Executors.newFixedThreadPool(2);
        for (Member member : List.of(memberA, memberB)) {
            pool.submit(() -> {
                TenantContext.set(new TenantContext.Context(member.getId(), tenant.getId(),
                        member.getOpenid(), "MEMBER"));
                try {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    orderService.createForMember(tenant.getId(), member.getId(),
                            new MemberOrderDtos.CreateRequest(List.of(
                                    new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                                    "并发抢购", null, null, "PICKUP", point.getId(), null, null),
                            "concurrent-" + member.getId());
                    successes.incrementAndGet();
                } catch (ApiException ex) {
                    assertEquals("STOCK_SHORTAGE", ex.getCode());
                    failures.incrementAndGet();
                } catch (Exception ex) {
                    failures.incrementAndGet();
                } finally {
                    TenantContext.clear();
                    done.countDown();
                }
            });
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        assertTrue(done.await(20, TimeUnit.SECONDS));
        pool.shutdownNow();

        assertEquals(1, successes.get());
        assertEquals(1, failures.get());
        assertEquals(0, products.findById(product.getId()).orElseThrow().getStock());
        assertEquals(1, orders.findByTenantIdOrderByCreatedAtDesc(tenant.getId(),
                org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements());
    }

    private Member member(Tenant tenant, String openid) {
        Member member = new Member();
        member.setTenantId(tenant.getId());
        member.setOpenid(openid);
        member.setNickname(openid);
        member.setPhone("13800000000");
        member.setPoints(0L);
        member.setTotalSpentCent(0L);
        member.setOrderCount(0);
        return members.saveAndFlush(member);
    }

    private PickupPoint pickup(Tenant tenant) {
        Community community = new Community();
        community.setTenantId(tenant.getId());
        community.setName("并发测试社区");
        community.setAddress("并发测试地址");
        community.setEnabled(true);
        communities.saveAndFlush(community);
        PickupPoint point = new PickupPoint();
        point.setTenantId(tenant.getId());
        point.setCommunityId(community.getId());
        point.setName("并发测试自提点");
        point.setAddress("并发测试地址");
        point.setEnabled(true);
        return pickupPoints.saveAndFlush(point);
    }

    private Product product(Tenant tenant) {
        Product product = new Product();
        product.setTenantId(tenant.getId());
        product.setName("最后一件商品");
        product.setDescription("并发库存测试");
        product.setPriceCent(1000L);
        product.setOriginalPriceCent(1000L);
        product.setStock(1);
        product.setSales(0);
        product.setOnSale(true);
        return products.saveAndFlush(product);
    }
}
