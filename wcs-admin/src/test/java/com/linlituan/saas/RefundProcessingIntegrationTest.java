package com.linlituan.saas;

import com.linlituan.saas.community.Community;
import com.linlituan.saas.community.CommunityRepository;
import com.linlituan.saas.community.PickupPoint;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.MemberOrderDtos;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderRefundRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.order.RefundGatewayPort;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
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

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wechat_saas_refund_processing_test;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.seed.enabled=false"
})
@ActiveProfiles("test")
@Import(RefundProcessingIntegrationTest.FakeGatewayConfig.class)
class RefundProcessingIntegrationTest {
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private CommunityRepository communities;
    @Autowired private PickupPointRepository pickupPoints;
    @Autowired private ProductRepository products;
    @Autowired private OrderService orders;
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderRefundRepository refundRepository;

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Test
    void asynchronousRefundOnlyRestoresInventoryAfterSuccessCallback() {
        Tenant tenant = new Tenant();
        tenant.setCode("refund-process-tenant");
        tenant.setName("异步退款租户");
        tenant.setStatus("ACTIVE");
        tenant.setExpiresAt(Instant.now().plusSeconds(86400));
        tenants.saveAndFlush(tenant);

        Member member = new Member();
        member.setTenantId(tenant.getId());
        member.setOpenid("refund-process-openid");
        member.setNickname("退款会员");
        member.setPhone("13800000000");
        member.setPoints(0L);
        member.setTotalSpentCent(0L);
        member.setOrderCount(0);
        members.saveAndFlush(member);

        Community community = new Community();
        community.setTenantId(tenant.getId());
        community.setName("退款社区");
        community.setAddress("退款社区地址");
        community.setEnabled(true);
        communities.saveAndFlush(community);
        PickupPoint point = new PickupPoint();
        point.setTenantId(tenant.getId());
        point.setCommunityId(community.getId());
        point.setName("退款自提点");
        point.setAddress("退款自提点地址");
        point.setEnabled(true);
        pickupPoints.saveAndFlush(point);

        Product product = new Product();
        product.setTenantId(tenant.getId());
        product.setName("退款商品");
        product.setDescription("退款测试");
        product.setPriceCent(5000L);
        product.setOriginalPriceCent(5000L);
        product.setStock(5);
        product.setSales(0);
        product.setOnSale(true);
        products.saveAndFlush(product);

        TenantContext.set(new TenantContext.Context(member.getId(), tenant.getId(), member.getOpenid(), "MEMBER"));
        Order order = orders.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(
                        new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "异步退款", null, null, "PICKUP", point.getId(), null, null), "refund-process-idem");
        orders.pay(tenant.getId(), order.getId());
        assertEquals(4, products.findById(product.getId()).orElseThrow().getStock());

        OrderRefund refund = orders.refund(tenant.getId(), order.getId(), null, "测试异步退款", "refund-process-event");
        assertEquals("PROCESSING", refund.getStatus());
        Order processing = orderRepository.findById(order.getId()).orElseThrow();
        assertEquals(5000L, processing.getRefundProcessingAmountCent());
        assertEquals(0L, processing.getRefundedAmountCent());
        assertEquals(4, products.findById(product.getId()).orElseThrow().getStock());

        orders.confirmRefund(tenant.getId(), refund.getRefundNo(), true);
        Order refunded = orderRepository.findById(order.getId()).orElseThrow();
        assertEquals("REFUNDED", refunded.getStatus());
        assertEquals(5000L, refunded.getRefundedAmountCent());
        assertEquals(0L, refunded.getRefundProcessingAmountCent());
        assertEquals(5, products.findById(product.getId()).orElseThrow().getStock());
        assertEquals(0L, members.findById(member.getId()).orElseThrow().getPoints());
        assertEquals("SUCCESS", refundRepository.findByRefundNo(refund.getRefundNo()).orElseThrow().getStatus());
    }

    @TestConfiguration
    static class FakeGatewayConfig {
        @Bean
        @Primary
        RefundGatewayPort processingRefundGateway() {
            return (tenantId, order, refundNo, amountCent, reason) -> RefundGatewayPort.Result.processing();
        }
    }
}
