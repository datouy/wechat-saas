package com.linlituan.saas;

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
import com.linlituan.saas.coupon.Coupon;
import com.linlituan.saas.coupon.CouponDtos;
import com.linlituan.saas.coupon.CouponRepository;
import com.linlituan.saas.coupon.CouponService;
import com.linlituan.saas.coupon.CouponTemplate;
import com.linlituan.saas.coupon.CouponTemplateRepository;
import com.linlituan.saas.groupbuy.GroupBuyDtos;
import com.linlituan.saas.groupbuy.GroupBuyService;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.MemberOrderDtos;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderRefund;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.order.OrderService;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.security.JwtService;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.tenant.TenantWechatConfigRepository;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SaasIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private TenantRepository tenants;
    @Autowired private MemberRepository members;
    @Autowired private UserAccountRepository users;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ProductRepository products;
    @Autowired private CommunityRepository communities;
    @Autowired private PickupPointRepository pickupPoints;
    @Autowired private CouponTemplateRepository couponTemplates;
    @Autowired private CouponRepository coupons;
    @Autowired private CouponService couponService;
    @Autowired private GroupBuyService groupBuyService;
    @Autowired private OrderService orderService;
    @Autowired private OrderRepository orders;
    @Autowired private AppointmentService appointmentService;
    @Autowired private AppointmentRepository appointments;
    @Autowired private TenantWechatConfigService wechatConfigs;
    @Autowired private TenantWechatConfigRepository wechatConfigRepository;
    @Autowired private NotificationOutboxRepository outbox;
    @Autowired private NotificationOutboxWorker outboxWorker;
    @Autowired private WechatPaymentService wechatPayments;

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

        mvc.perform(put("/api/auth/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"password123\",\"newPassword\":\"new-owner-pass\"}"))
                .andExpect(status().isOk());
        assertTrue(passwordEncoder.matches("new-owner-pass",
                users.findById(owner.getId()).orElseThrow().getPasswordHash()));

        mvc.perform(put("/api/admin/users/" + owner.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andExpect(status().isBadRequest());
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
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(product.getId(), 1)),
                        "", null, null, "PICKUP", point.getId(), null), "real-payment-idem");
        assertEquals("WECHAT", order.getPaymentMode());
        ApiException error = assertThrows(ApiException.class,
                () -> wechatPayments.pay(tenant.getId(), member.getId(), order.getId()));
        assertEquals("PAYMENT_DISABLED", error.getCode());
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
                List.of(new MemberOrderDtos.ItemRequest(product.getId(), 1)), "测试订单",
                coupon.getId(), null, "PICKUP", point.getId(), null);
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
        UserAccount owner = user(tenant, "group-owner", "OWNER");
        PickupPoint point = pickup(tenant);
        Product product = product(tenant, "拼团商品", 5);
        TenantContext.set(new TenantContext.Context(owner.getId(), tenant.getId(), owner.getUsername(), "OWNER"));
        var group = groupBuyService.create(tenant.getId(), new GroupBuyDtos.CreateRequest(
                "两人团", product.getId(), 3000L, 2, 5, Instant.now().plusSeconds(3600)));
        setMemberContext(member, tenant);
        groupBuyService.join(tenant.getId(), group.getId(), member.getId());
        Order order = orderService.createForMember(tenant.getId(), member.getId(),
                new MemberOrderDtos.CreateRequest(List.of(new MemberOrderDtos.ItemRequest(product.getId(), 1)),
                        "团购订单", null, group.getId(), "PICKUP", point.getId(), null), "group-idem-1");
        assertEquals(3000L, order.getPayAmountCent());
        assertEquals(3000L, orderService.pay(tenant.getId(), order.getId()).getPayAmountCent());
    }

    @Test
    void tenantSecretsAreEncryptedAndOutboxWorkerProcessesMockMessages() {
        Tenant tenant = tenant("wechat-tenant", "ACTIVE");
        Member member = member(tenant, "wechat-openid");
        TenantWechatConfigService.AdminView updated = wechatConfigs.update(tenant.getId(),
                new TenantWechatConfigService.UpdateRequest("wx-app", "plain-secret", null, null,
                        null, null, null, null, null, "{}", true, false));
        assertTrue(updated.hasAppSecret());
        assertTrue(wechatConfigRepository.findByTenantId(tenant.getId()).orElseThrow()
                .getAppSecretCipher().startsWith("enc:v1:"));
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
