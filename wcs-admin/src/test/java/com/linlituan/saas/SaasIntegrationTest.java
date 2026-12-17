package com.linlituan.saas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.appointment.AppointmentDtos;
import com.linlituan.saas.appointment.AppointmentRepository;
import com.linlituan.saas.appointment.AppointmentService;
import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.community.Community;
import com.linlituan.saas.community.CommunityRepository;
import com.linlituan.saas.community.PickupPoint;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.cart.CartDtos;
import com.linlituan.saas.cart.CartService;
import com.linlituan.saas.coupon.Coupon;
import com.linlituan.saas.coupon.CouponDtos;
import com.linlituan.saas.coupon.CouponRepository;
import com.linlituan.saas.coupon.CouponService;
import com.linlituan.saas.coupon.CouponTemplate;
import com.linlituan.saas.coupon.CouponTemplateRepository;
import com.linlituan.saas.finance.PaymentReconciliationService;
import com.linlituan.saas.groupbuy.GroupBuyDtos;
import com.linlituan.saas.groupbuy.GroupBuyService;
import com.linlituan.saas.groupbuy.GroupBuyExpiryWorker;
import com.linlituan.saas.groupbuy.GroupBuySessionRepository;
import com.linlituan.saas.inventory.StoreManagementService;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.MemberOrderDtos;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductCategoryDtos;
import com.linlituan.saas.product.ProductCategoryService;
import com.linlituan.saas.product.ProductBehaviorEventRepository;
import com.linlituan.saas.product.ProductBehaviorService;
import com.linlituan.saas.product.ProductDiscoveryService;
import com.linlituan.saas.product.ProductDtos;
import com.linlituan.saas.product.ProductMetricDailyRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSearchService;
import com.linlituan.saas.product.ProductService;
import com.linlituan.saas.product.ProductSkuRepository;
import com.linlituan.saas.ranking.RankingService;
import com.linlituan.saas.security.JwtService;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
import com.linlituan.saas.tenant.Store;
import com.linlituan.saas.tenant.StoreRepository;
import com.linlituan.saas.wechat.NotificationOutbox;
import com.linlituan.saas.wechat.NotificationOutboxRepository;
import com.linlituan.saas.wechat.NotificationOutboxWorker;
import com.linlituan.saas.wechat.TenantWechatConfigService;
import com.linlituan.saas.wechat.WechatPaymentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SaasIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtService jwt;
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private UserAccountRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ProductRepository products;
    @Autowired private ProductService productService;
    @Autowired private ProductCategoryService productCategories;
    @Autowired private ProductSearchService productSearch;
    @Autowired private ProductSkuRepository productSkus;
    @Autowired private ProductBehaviorService productBehavior;
    @Autowired private ProductBehaviorEventRepository behaviorEvents;
    @Autowired private ProductMetricDailyRepository productMetrics;
    @Autowired private ProductDiscoveryService discovery;
    @Autowired private RankingService rankings;
    @Autowired private CartService cartService;
    @Autowired private CommunityRepository communities;
    @Autowired private PickupPointRepository pickupPoints;
    @Autowired private CouponTemplateRepository couponTemplates;
    @Autowired private CouponRepository coupons;
    @Autowired private CouponService couponService;
    @Autowired private PaymentReconciliationService reconciliation;
    @Autowired private GroupBuyService groupBuyService;
    @Autowired private GroupBuyExpiryWorker groupBuyExpiryWorker;
    @Autowired private GroupBuySessionRepository groupBuySessions;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orders;
    @Autowired private AppointmentService appointmentService;
    @Autowired private AppointmentRepository appointments;
    @Autowired private TenantWechatConfigService wechatConfigs;
    @Autowired private TenantWechatConfigRepository wechatConfigRepository;
    @Autowired private NotificationOutboxRepository outbox;
    @Autowired private NotificationOutboxWorker outboxWorker;
    @Autowired private WechatPaymentService wechatPayments;
    @Autowired private StoreManagementService storeManagement;
    @Autowired private StoreRepository stores;

    @AfterEach
    void clearContext() {
        TenantContext.clear();
    }

    @Test
    void roleBoundariesProtectAdminQueries() throws Exception {
        Tenant tenant = tenant("role-tenant", "ACTIVE");
        Member member = member(tenant, "role-openid");
        UserAccount owner = user(tenant, "owner", "OWNER");
        String memberToken = jwt.issueMember(member.getId(), tenant.getId(), member.getOpenid(), member.getNickname());
        String adminToken = jwt.issue(owner.getId(), tenant.getId(), owner.getUsername(), owner.getRole());
        Product product = product(tenant, "边界测试商品", 5);

        mvc.perform(get("/api/admin/members").header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/member/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk());
        mvc.perform(get("/api/member/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk());
        assertTrue(product.getId() > 0);
    }

    @Test
    void healthProbesArePublicAndOwnerCanManageStaffPasswords() throws Exception {
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        Tenant tenant = tenant("staff-tenant", "ACTIVE");
        UserAccount owner = user(tenant, "staff-owner", "OWNER");
        String ownerToken = jwt.issue(owner.getId(), tenant.getId(), owner.getUsername(), owner.getRole());

        mvc.perform(post("/api/admin/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"staff-manager\",\"password\":\"manager-pass-1\","
                                + "\"displayName\":\"运营经理\",\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("MANAGER"));

        UserAccount manager = users.findByTenantIdAndUsername(tenant.getId(), "staff-manager").orElseThrow();
        String managerToken = jwt.issue(manager.getId(), tenant.getId(), manager.getUsername(), manager.getRole());
        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/admin/users/" + manager.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"FULFILLMENT\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/admin/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + managerToken))
                .andExpect(status().isUnauthorized());

        mvc.perform(put("/api/admin/users/" + owner.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(put("/api/auth/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"password123\",\"newPassword\":\"new-owner-pass\"}"))
                .andExpect(status().isOk());
        assertTrue(passwordEncoder.matches("new-owner-pass",
                users.findById(owner.getId()).orElseThrow().getPasswordHash()));
        mvc.perform(get("/api/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void realPaymentModeRefusesToChargeWithoutTenantPaymentConfiguration() {
        Tenant tenant = tenant("real-payment-tenant", "ACTIVE");
        Member member = member(tenant, "real-payment-openid");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "真实支付商品", 5);
        wechatConfigs.update(tenant.getId(), new TenantWechatConfigService.UpdateRequest(
                null, null, null, null, null, null, null, null, null, null, false, true));
        setMemberContext(member, tenant);
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "", null, null, "PICKUP", point.getId(), null, null), "real-payment-idem");
        assertEquals("WECHAT", order.getPaymentMode());
        ApiException error = assertThrows(ApiException.class,
                () -> wechatPayments.pay(tenant.getId(), member.getId(), order.getId()));
        assertEquals("PAYMENT_DISABLED", error.getCode());
    }

    @Test
    void ownerCannotManuallyConfirmARealWechatPayment() throws Exception {
        Tenant tenant = tenant("manual-pay-tenant", "ACTIVE");
        Member member = member(tenant, "manual-pay-openid");
        UserAccount owner = user(tenant, "manual-pay-owner", "OWNER");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "真实支付门禁商品", 5);
        wechatConfigs.update(tenant.getId(), new TenantWechatConfigService.UpdateRequest(
                null, null, null, null, null, null, null, null, null, null, false, true));
        setMemberContext(member, tenant);
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "", null, null, "PICKUP", point.getId(), null, null), "manual-pay-idem");

        String token = jwt.issue(owner.getId(), tenant.getId(), owner.getUsername(), owner.getRole());
        mvc.perform(post("/api/admin/orders/" + order.getId() + "/pay")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REAL_PAYMENT_REQUIRED"));
        assertEquals("PENDING", orders.findById(order.getId()).orElseThrow().getStatus());
    }

    @Test
    void staffCannotMoveAnotherStoresWarehouseIntoTheirScope() throws Exception {
        Tenant tenant = tenant("store-scope-tenant", "ACTIVE");
        tenant.setMaxStores(2);
        tenants.saveAndFlush(tenant);
        var storeA = storeManagement.saveStore(tenant.getId(), null,
                new StoreManagementService.StoreRequest("A", "门店 A", "地址 A", null, true, true));
        var storeB = storeManagement.saveStore(tenant.getId(), null,
                new StoreManagementService.StoreRequest("B", "门店 B", "地址 B", null, true, false));
        var warehouseB = storeManagement.saveWarehouse(tenant.getId(), null,
                new StoreManagementService.WarehouseRequest(storeB.id(), "B-WH", "B 仓", "B 仓地址", true, true));
        UserAccount manager = user(tenant, "store-a-manager", "MANAGER");
        manager.setStoreId(storeA.id());
        users.saveAndFlush(manager);

        String token = jwt.issue(manager.getId(), tenant.getId(), manager.getUsername(), manager.getRole());
        mvc.perform(put("/api/admin/store-operations/warehouses/" + warehouseB.id())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"storeId\":" + storeA.id()
                                + ",\"code\":\"B-WH\",\"name\":\"被迁移仓库\",\"enabled\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STORE_SCOPE"));
    }

    @Test
    void duplicatePaymentAndRefundSettlementCallbacksAreIdempotent() {
        Tenant tenant = tenant("duplicate-callback-tenant", "ACTIVE");
        Member member = member(tenant, "duplicate-callback-openid");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "回调幂等商品", 3);
        setMemberContext(member, tenant);
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "", null, null, "PICKUP", point.getId(), null, null), "duplicate-callback-order");

        orderService.pay(tenant.getId(), order.getId());
        orderService.pay(tenant.getId(), order.getId());
        assertEquals(50L, members.findById(member.getId()).orElseThrow().getPoints());

        OrderRefund refund = orderService.refund(tenant.getId(), order.getId(), null, "重复通知", "duplicate-refund");
        orderService.confirmRefund(tenant.getId(), refund.getRefundNo(), true);
        orderService.confirmRefund(tenant.getId(), refund.getRefundNo(), true);
        assertEquals(0L, members.findById(member.getId()).orElseThrow().getPoints());
        assertEquals(3, products.findById(product.getId()).orElseThrow().getStock());
        assertEquals("REFUNDED", orders.findById(order.getId()).orElseThrow().getStatus());
    }

    @Test
    void dailyReconciliationQueryRunsOnPortableSql() {
        Tenant tenant = tenant("reconciliation-query-tenant", "ACTIVE");
        assertTrue(reconciliation.daily(tenant.getId(), 7).isEmpty());
    }

    @Test
    void productCenterManagesCategorySkuSearchAndRichContent() {
        Tenant tenant = tenant("product-center-tenant", "ACTIVE");
        UserAccount owner = user(tenant, "product-owner", "OWNER");
        TenantContext.set(new TenantContext.Context(owner.getId(), tenant.getId(), owner.getUsername(), "OWNER"));
        var parent = productCategories.create(tenant.getId(),
                new ProductCategoryDtos.Request(null, "生鲜", null, 1, true));
        var child = productCategories.create(tenant.getId(),
                new ProductCategoryDtos.Request(parent.id(), "水果", null, 1, true));
        ProductDtos.SpecRequest color = new ProductDtos.SpecRequest("颜色", List.of("红", "青"));
        Product created = productService.create(tenant.getId(), new ProductDtos.CreateRequest(
                "脆甜苹果", "社区果园直采", null, child.id(),
                "<p>产地直发</p><script>alert(1)</script>", List.of("https://example.com/a.jpg"), "箱",
                1990L, 2390L, 5, true, List.of(color),
                List.of(new ProductDtos.SkuRequest(null, "APPLE-RED", Map.of("颜色", "红"),
                                1990L, 2390L, 3, null, true),
                        new ProductDtos.SkuRequest(null, "APPLE-GREEN", Map.of("颜色", "青"),
                                2190L, 2590L, 2, null, true))));

        var detail = productService.detailView(created);
        assertEquals(2, detail.skus().size());
        assertEquals("红 / 青", String.join(" / ", detail.specs().get(0).values()));
        assertTrue(detail.detailHtml().contains("产地直发"));
        assertFalse(detail.detailHtml().contains("script"));
        assertEquals(5, productSkus.findByTenantIdAndProductIdOrderByIdAsc(tenant.getId(), created.getId()).stream()
                .mapToInt(sku -> sku.getStock()).sum());

        Member cartMember = member(tenant, "product-cart-openid");
        setMemberContext(cartMember, tenant);
        cartService.add(tenant.getId(), cartMember.getId(),
                new CartDtos.AddRequest(created.getId(), detail.skus().get(0).id(), 1));
        cartService.add(tenant.getId(), cartMember.getId(),
                new CartDtos.AddRequest(created.getId(), detail.skus().get(1).id(), 1));
        assertEquals(2, cartService.list(tenant.getId(), cartMember.getId()).size());

        var page = productSearch.search(tenant.getId(), "苹果", parent.id(), "price_desc", 1, 20,
                false, null, false);
        assertEquals(1, page.totalElements());
        assertEquals("脆甜苹果", page.content().get(0).name());
    }

    @Test
    void behaviorEventsDriveHotRecommendationsAndProductRanking() {
        Tenant tenant = tenant("behavior-tenant", "ACTIVE");
        Member member = member(tenant, "behavior-openid");
        UserAccount owner = user(tenant, "behavior-owner", "OWNER");
        PickupPoint point = pickup(tenant);
        TenantContext.set(new TenantContext.Context(owner.getId(), tenant.getId(), owner.getUsername(), "OWNER"));
        var category = productCategories.create(tenant.getId(),
                new ProductCategoryDtos.Request(null, "社区食品", null, 1, true));
        Product first = productService.create(tenant.getId(), new ProductDtos.CreateRequest(
                "积分测试面包", "早餐", null, category.id(), null, List.of(), "袋",
                5000L, 5000L, 10, true, List.of(), List.of()));
        Product second = productService.create(tenant.getId(), new ProductDtos.CreateRequest(
                "推荐测试牛奶", "早餐搭配", null, category.id(), null, List.of(), "瓶",
                1800L, 1800L, 10, true, List.of(), List.of()));
        setMemberContext(member, tenant);
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(
                        new MemberOrderDtos.ItemRequest(first.getId(), null, 1)),
                        "行为测试", null, null, "PICKUP", point.getId(), null, null), "behavior-idem");
        orderService.pay(tenant.getId(), order.getId());
        Order repeat = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(
                        new MemberOrderDtos.ItemRequest(first.getId(), null, 1)),
                        "复购测试", null, null, "PICKUP", point.getId(), null, null), "behavior-repeat-idem");
        orderService.pay(tenant.getId(), repeat.getId());
        productBehavior.recordView(tenant.getId(), member.getId(), second.getId(), null);

        assertTrue(behaviorEvents.findAll().stream().anyMatch(event -> event.getEventType().equals("PURCHASE")));
        assertTrue(behaviorEvents.findAll().stream().anyMatch(event -> event.getEventType().equals("REPURCHASE")));
        assertTrue(productMetrics.findByTenantIdAndProductIdAndMetricDate(
                tenant.getId(), first.getId(), LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"))).isPresent());
        assertTrue(discovery.hot(tenant.getId(), 7, 10).stream()
                .anyMatch(product -> product.id().equals(first.getId())));
        assertTrue(discovery.recommendations(tenant.getId(), member.getId(), 10).stream()
                .anyMatch(product -> product.id().equals(second.getId())));
        var board = rankings.board(tenant.getId(), "PRODUCT", 7);
        assertTrue(board.entries().stream().anyMatch(entry -> entry.name().equals("积分测试面包")));
    }

    @Test
    void unpaidGroupSessionExpiresAndRefundsPaidOrders() {
        Tenant tenant = tenant("group-expiry-tenant", "ACTIVE");
        Member member = member(tenant, "group-expiry-openid");
        UserAccount owner = user(tenant, "group-expiry-owner", "OWNER");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "超时拼团商品", 5);
        TenantContext.set(new TenantContext.Context(owner.getId(), tenant.getId(), owner.getUsername(), "OWNER"));
        var group = groupBuyService.create(tenant.getId(), new GroupBuyDtos.CreateRequest(
                "超时团", product.getId(), null, "", null, 3000L, 2, 5, 1, 1,
                Instant.now().plusSeconds(3600)));
        setMemberContext(member, tenant);
        var session = groupBuyService.startSession(tenant.getId(), group.getId(), member.getId());
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(
                        new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "超时拼团订单", null, group.getId(), "PICKUP", point.getId(), null, session.id()),
                "group-expiry-order");
        orderService.pay(tenant.getId(), order.getId());
        var sessionEntity = groupBuySessions.findById(session.id()).orElseThrow();
        sessionEntity.setEndAt(Instant.now().minusSeconds(1));
        groupBuySessions.saveAndFlush(sessionEntity);

        groupBuyExpiryWorker.expireSessions();

        assertEquals("FAILED", groupBuySessions.findById(session.id()).orElseThrow().getStatus());
        assertEquals("REFUNDED", orders.findById(order.getId()).orElseThrow().getStatus());
    }

    @Test
    void disabledTenantIsRejectedEvenWithValidToken() throws Exception {
        Tenant tenant = tenant("disabled-tenant", "ACTIVE");
        Member member = member(tenant, "disabled-openid");
        String token = jwt.issueMember(member.getId(), tenant.getId(), member.getOpenid(), member.getNickname());
        tenant.setStatus("SUSPENDED");
        tenants.saveAndFlush(tenant);

        mvc.perform(get("/api/member/products").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberOrderQueriesAreScopedToTenantAndMember() throws Exception {
        Tenant tenantA = tenant("scope-a", "ACTIVE");
        Tenant tenantB = tenant("scope-b", "ACTIVE");
        Member memberA = member(tenantA, "scope-openid-a");
        Member memberB = member(tenantB, "scope-openid-b");
        Order other = new Order();
        other.setTenantId(tenantB.getId());
        other.setMemberId(memberB.getId());
        other.setOrderNo("NT-SCOPE-B-1");
        other.setStatus("PENDING");
        other.setPaymentMode("WECHAT_MOCK");
        other.setGoodsAmountCent(1000L);
        other.setPayAmountCent(1000L);
        orders.saveAndFlush(other);

        String tokenA = jwt.issueMember(memberA.getId(), tenantA.getId(), memberA.getOpenid(), memberA.getNickname());
        String tokenB = jwt.issueMember(memberB.getId(), tenantB.getId(), memberB.getOpenid(), memberB.getNickname());
        mvc.perform(get("/api/member/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(get("/api/member/orders").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    void checkoutCouponRefundAndIdempotencyStayConsistent() {
        Tenant tenant = tenant("order-tenant", "ACTIVE");
        Member member = member(tenant, "order-openid");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "团购青菜", 10);
        setMemberContext(member, tenant);
        CouponTemplate template = couponService.createTemplate(tenant.getId(),
                new CouponDtos.TemplateRequest("满40减10", 4000L, 1000L, 30, 1, true));
        Coupon coupon = couponService.claim(tenant.getId(), template.getId(), member.getId());

        MemberOrderDtos.CreateRequest request = new MemberOrderDtos.CreateRequest(
                List.of(new MemberOrderDtos.ItemRequest(product.getId(), null, 1)), "测试订单",
                coupon.getId(), null, "PICKUP", point.getId(), null, null);
        Order first = orderService.createForMember(tenant.getId(), member.getId(), request, "idem-order-1");
        Order second = orderService.createForMember(tenant.getId(), member.getId(), request, "idem-order-1");

        assertEquals(first.getId(), second.getId());
        assertEquals(4000L, first.getPayAmountCent());
        assertEquals(9, products.findById(product.getId()).orElseThrow().getStock());
        assertEquals("RESERVED", coupons.findById(coupon.getId()).orElseThrow().getStatus());

        orderService.pay(tenant.getId(), first.getId());
        assertEquals(1, products.findById(product.getId()).orElseThrow().getSales());
        assertEquals(40L, members.findById(member.getId()).orElseThrow().getPoints());
        assertEquals("USED", coupons.findById(coupon.getId()).orElseThrow().getStatus());

        OrderRefund refund = orderService.refund(tenant.getId(), first.getId(), null, "全额退款", "idem-refund-1");
        OrderRefund duplicate = orderService.refund(tenant.getId(), first.getId(), null, "重试", "idem-refund-1");
        assertEquals(refund.getId(), duplicate.getId());
        assertEquals(10, products.findById(product.getId()).orElseThrow().getStock());
        assertEquals(0, products.findById(product.getId()).orElseThrow().getSales());
        assertEquals(0L, members.findById(member.getId()).orElseThrow().getPoints());
        assertEquals(0L, members.findById(member.getId()).orElseThrow().getTotalSpentCent());
        assertEquals("UNUSED", coupons.findById(coupon.getId()).orElseThrow().getStatus());
        assertEquals("REFUNDED", orders.findById(first.getId()).orElseThrow().getStatus());
    }

    @Test
    void couponLimitAndAppointmentCapacityAreEnforced() {
        Tenant tenant = tenant("limit-tenant", "ACTIVE");
        Member firstMember = member(tenant, "limit-openid-1");
        Member secondMember = member(tenant, "limit-openid-2");
        setMemberContext(firstMember, tenant);
        CouponTemplate template = couponService.createTemplate(tenant.getId(),
                new CouponDtos.TemplateRequest("限领券", 0L, 500L, 30, 1, true));
        couponService.claim(tenant.getId(), template.getId(), firstMember.getId());
        ApiException couponError = assertThrows(ApiException.class,
                () -> couponService.claim(tenant.getId(), template.getId(), firstMember.getId()));
        assertEquals("COUPON_LIMIT", couponError.getCode());

        AppointmentDtos.ServiceRequest serviceRequest = new AppointmentDtos.ServiceRequest(
                "社区理发", 0L, 30, 1, List.of("09:00"), true);
        var appointment = appointmentService.create(tenant.getId(), serviceRequest);
        String tomorrow = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(1).toString();
        appointmentService.book(tenant.getId(), appointment.getId(), firstMember.getId(),
                new AppointmentDtos.BookRequest(appointment.getId(), tomorrow, "09:00", ""));
        ApiException slotError = assertThrows(ApiException.class, () -> appointmentService.book(
                tenant.getId(), appointment.getId(), secondMember.getId(),
                new AppointmentDtos.BookRequest(appointment.getId(), tomorrow, "09:00", "")));
        assertEquals("APPOINTMENT_FULL", slotError.getCode());
        assertEquals(1, appointments.findByTenantIdOrderByAppointmentDateAscSlotAsc(tenant.getId()).size());
    }

    @Test
    void groupBuyPriceIsAppliedToCheckout() {
        Tenant tenant = tenant("group-tenant", "ACTIVE");
        Member member = member(tenant, "group-openid");
        Member secondMember = member(tenant, "group-openid-2");
        UserAccount owner = user(tenant, "group-owner", "OWNER");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "拼团商品", 5);
        TenantContext.set(new TenantContext.Context(owner.getId(), tenant.getId(), owner.getUsername(), "OWNER"));
        var group = groupBuyService.create(tenant.getId(), new GroupBuyDtos.CreateRequest(
                "两人团", product.getId(), null, "测试拼团", null, 3000L, 2, 5, 1, 60,
                Instant.now().plusSeconds(3600)));
        setMemberContext(member, tenant);
        var session = groupBuyService.startSession(tenant.getId(), group.getId(), member.getId());
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "团购订单", null, group.getId(), "PICKUP", point.getId(), null, session.id()),
                "group-idem-1");
        assertEquals(3000L, order.getPayAmountCent());
        assertEquals(3000L, orderService.pay(tenant.getId(), order.getId()).getPayAmountCent());
        ApiException duplicate = assertThrows(ApiException.class, () -> groupBuyService.quote(
                tenant.getId(), group.getId(), session.id(), member.getId(), product.getId(), null));
        assertEquals("GROUP_ORDER_EXISTS", duplicate.getCode());

        setMemberContext(secondMember, tenant);
        groupBuyService.joinSession(tenant.getId(), session.id(), secondMember.getId());
        Order secondOrder = orderService.createForMember(tenant.getId(), secondMember.getId(),
                new MemberOrderDtos.CreateRequest(List.of(
                        new MemberOrderDtos.ItemRequest(product.getId(), null, 1)),
                        "团购订单二", null, group.getId(), "PICKUP", point.getId(), null, session.id()),
                "group-idem-2");
        orderService.pay(tenant.getId(), secondOrder.getId());
        var completed = groupBuyService.get(tenant.getId(), group.getId(), secondMember.getId());
        assertTrue(completed.sessions().stream().anyMatch(item -> item.id().equals(session.id())
                && "SUCCESS".equals(item.status()) && item.paidCount() == 2));
    }

    @Test
    void tenantSecretsAreEncryptedAndOutboxWorkerProcessesMockMessages() {
        Tenant tenant = tenant("wechat-tenant", "ACTIVE");
        Member member = member(tenant, "wechat-openid");
        TenantWechatConfigService.AdminView updated = wechatConfigs.update(tenant.getId(),
                new TenantWechatConfigService.UpdateRequest("wx-app", "plain-secret", null, null,
                        null, null, null, null, null, "{}", true, false));
        assertTrue(updated.hasAppSecret());
        String ciphertext = wechatConfigRepository.findByTenantId(tenant.getId()).orElseThrow()
                .getAppSecretCipher();
        assertTrue(ciphertext.startsWith("enc:v2:"));
        assertFalse(ciphertext.contains("plain-secret"));
        assertEquals("plain-secret", wechatConfigs.runtime(tenant.getId()).appSecret());

        NotificationOutbox item = new NotificationOutbox();
        item.setTenantId(tenant.getId());
        item.setMemberId(member.getId());
        item.setEvent("test");
        item.setTitle("测试");
        item.setTemplateId("mock-template");
        item.setPage("pages/orders/orders");
        item.setPayloadJson("{}");
        item.setStatus("QUEUED");
        outbox.saveAndFlush(item);
        outboxWorker.processBatch();
        assertEquals("MOCKED", outbox.findById(item.getId()).orElseThrow().getStatus());
    }

    @Test
    void wechatLogoutRevokesRefreshTokenWithoutRequiringAnAccessToken() throws Exception {
        Tenant tenant = tenant("wechat-logout-tenant", "ACTIVE");
        String loginBody = objectMapper.writeValueAsString(Map.of(
                "code", "logout-code", "tenantCode", tenant.getCode()));
        String loginJson = mvc.perform(post("/api/wx/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode login = objectMapper.readTree(loginJson).path("data");
        String refreshToken = login.path("refreshToken").asText();
        assertFalse(refreshToken.isBlank());

        mvc.perform(post("/api/wx/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mvc.perform(post("/api/wx/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REFRESH_INVALID"));
    }

    @Test
    void oneWechatMerchantCannotBeBoundToMultipleTenants() {
        Tenant tenantA = tenant("merchant-a", "ACTIVE");
        Tenant tenantB = tenant("merchant-b", "ACTIVE");
        wechatConfigs.update(tenantA.getId(), new TenantWechatConfigService.UpdateRequest(
                null, null, "1900000109", null, null, null, null, null, null, null, false, true));

        ApiException error = assertThrows(ApiException.class, () -> wechatConfigs.update(tenantB.getId(),
                new TenantWechatConfigService.UpdateRequest(
                        null, null, "1900000109", null, null, null, null, null, null, null, false, true)));

        assertEquals("WECHAT_MCH_EXISTS", error.getCode());
    }

    private Tenant tenant(String code, String status) {
        Tenant tenant = new Tenant();
        tenant.setCode(code);
        tenant.setName(code);
        tenant.setStatus(status);
        tenant.setExpiresAt(Instant.now().plusSeconds(86400));
        return tenants.saveAndFlush(tenant);
    }

    private Member member(Tenant tenant, String openid) {
        Member member = new Member();
        member.setTenantId(tenant.getId());
        member.setOpenid(openid);
        member.setNickname("测试会员");
        member.setPhone("13800000000");
        member.setPoints(0L);
        member.setTotalSpentCent(0L);
        member.setOrderCount(0);
        return members.saveAndFlush(member);
    }

    private UserAccount user(Tenant tenant, String username, String role) {
        UserAccount user = new UserAccount();
        user.setTenantId(tenant.getId());
        user.setUsername(username);
        user.setDisplayName("测试管理员");
        user.setPasswordHash(passwordEncoder.encode("password123"));
        user.setRole(role);
        user.setStatus("ACTIVE");
        return users.saveAndFlush(user);
    }

    private Product product(Tenant tenant, String name, int stock) {
        Product product = new Product();
        product.setTenantId(tenant.getId());
        product.setName(name);
        product.setDescription("测试商品");
        product.setPriceCent(5000L);
        product.setOriginalPriceCent(6000L);
        product.setStock(stock);
        product.setSales(0);
        product.setOnSale(true);
        return products.saveAndFlush(product);
    }

    private PickupPoint pickup(Tenant tenant) {
        Community community = new Community();
        community.setTenantId(tenant.getId());
        community.setName("测试社区");
        community.setAddress("测试社区地址");
        community.setEnabled(true);
        communities.saveAndFlush(community);
        PickupPoint point = new PickupPoint();
        point.setTenantId(tenant.getId());
        point.setCommunityId(community.getId());
        point.setName("测试自提点");
        point.setAddress("测试自提地址");
        point.setEnabled(true);
        return pickupPoints.saveAndFlush(point);
    }

    private void setMemberContext(Member member, Tenant tenant) {
        TenantContext.set(new TenantContext.Context(member.getId(), tenant.getId(), member.getOpenid(), "MEMBER"));
    }
}
