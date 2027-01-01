package com.linlituan.saas.config;

import com.linlituan.saas.auth.UserAccount;
import com.linlituan.saas.auth.UserAccountRepository;
import com.linlituan.saas.community.Community;
import com.linlituan.saas.community.CommunityRepository;
import com.linlituan.saas.community.PickupPoint;
import com.linlituan.saas.community.PickupPointRepository;
import com.linlituan.saas.finance.PaymentLedgerListener;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderItem;
import com.linlituan.saas.order.OrderItemRepository;
import com.linlituan.saas.order.OrderRepository;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductCategory;
import com.linlituan.saas.product.ProductCategoryRepository;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.tenant.Tenant;
import com.linlituan.saas.tenant.TenantRepository;
import com.linlituan.saas.tenant.Store;
import com.linlituan.saas.tenant.StoreRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class DataBootstrap implements ApplicationRunner {
    private final Environment environment;
    private final TenantRepository tenants;
    private final UserAccountRepository users;
    private final MemberRepository members;
    private final ProductCategoryRepository categories;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final PasswordEncoder passwordEncoder;
    private final CommunityRepository communities;
    private final PickupPointRepository pickupPoints;
    private final StoreRepository stores;
    private final PaymentLedgerListener paymentLedger;

    public DataBootstrap(Environment environment, TenantRepository tenants, UserAccountRepository users,
                         MemberRepository members, ProductCategoryRepository categories, ProductRepository products,
                         OrderRepository orders, OrderItemRepository orderItems, PasswordEncoder passwordEncoder,
                         CommunityRepository communities, PickupPointRepository pickupPoints,
                         StoreRepository stores, PaymentLedgerListener paymentLedger) {
        this.environment = environment;
        this.tenants = tenants;
        this.users = users;
        this.members = members;
        this.categories = categories;
        this.products = products;
        this.orders = orders;
        this.orderItems = orderItems;
        this.passwordEncoder = passwordEncoder;
        this.communities = communities;
        this.pickupPoints = pickupPoints;
        this.stores = stores;
        this.paymentLedger = paymentLedger;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!environment.getProperty("app.seed.enabled", Boolean.class, true)) {
            tenants.findByCode("t-default").ifPresent(this::ensureDemoPaymentLedger);
            return;
        }
        if (tenants.findByCode("t-default").isPresent()) {
            ensurePlatformTenant();
            ensureDemoPaymentLedger(tenants.findByCode("t-default").orElseThrow());
            return;
        }
        Tenant tenant = new Tenant();
        tenant.setCode("t-default");
        tenant.setName("邻里团示范社区");
        tenant.setStatus("ACTIVE");
        tenants.save(tenant);

        Store store = new Store();
        store.setTenantId(tenant.getId());
        store.setCode("default");
        store.setName("邻里团示范门店");
        store.setEnabled(true);
        store.setIsDefault(true);
        stores.save(store);

        UserAccount admin = new UserAccount();
        admin.setTenantId(tenant.getId());
        admin.setUsername("admin");
        admin.setDisplayName("经营管理员");
        admin.setRole("OWNER");
        admin.setStatus("ACTIVE");
        admin.setPasswordHash(passwordEncoder.encode(seedPassword("app.seed.admin-password",
                "APP_SEED_ADMIN_PASSWORD")));
        users.save(admin);

        ProductCategory vegetables = new ProductCategory();
        vegetables.setTenantId(tenant.getId());
        vegetables.setName("生鲜蔬果");
        vegetables.setSortOrder(1);
        categories.save(vegetables);

        ProductCategory daily = new ProductCategory();
        daily.setTenantId(tenant.getId());
        daily.setName("社区日用");
        daily.setSortOrder(2);
        categories.save(daily);

        Community community = new Community();
        community.setTenantId(tenant.getId());
        community.setName("邻里团示范社区");
        community.setAddress("示范社区东门服务中心");
        community.setContactName("社区运营");
        community.setContactPhone("13800000000");
        community.setEnabled(true);
        communities.save(community);

        PickupPoint pickupPoint = new PickupPoint();
        pickupPoint.setTenantId(tenant.getId());
        pickupPoint.setCommunityId(community.getId());
        pickupPoint.setName("东门自提点");
        pickupPoint.setAddress("示范社区东门服务中心");
        pickupPoint.setContactName("社区运营");
        pickupPoint.setContactPhone("13800000000");
        pickupPoint.setEnabled(true);
        pickupPoints.save(pickupPoint);

        Product greens = product(tenant.getId(), vegetables.getId(), "有机小青菜", "当日采摘，社区直送", 1280L, 1680L, 120);
        Product eggs = product(tenant.getId(), vegetables.getId(), "散养土鸡蛋", "30枚装", 2980L, 3580L, 80);
        Product rice = product(tenant.getId(), daily.getId(), "五常香米", "5kg 家庭装", 4580L, 5280L, 60);
        Product tissue = product(tenant.getId(), daily.getId(), "竹浆抽纸", "12包整箱", 2380L, 2880L, 90);
        products.saveAll(List.of(greens, eggs, rice, tissue));

        Member m1 = member(tenant.getId(), "mock-openid-1", "林女士", "13800000001", 120, 12800L, 2);
        Member m2 = member(tenant.getId(), "mock-openid-2", "周先生", "13800000002", 60, 6380L, 1);
        Member m3 = member(tenant.getId(), "mock-openid-3", "陈阿姨", "13800000003", 210, 18600L, 3);
        members.saveAll(List.of(m1, m2, m3));

        Order order = new Order();
        order.setTenantId(tenant.getId());
        order.setMemberId(m1.getId());
        order.setOrderNo("NT202611270001");
        order.setStatus("PAID");
        order.setPaymentMode("MOCK");
        order.setGoodsAmountCent(4260L);
        order.setPayAmountCent(4260L);
        order.setPaidAt(Instant.now());
        orders.save(order);
        paymentLedger.onPaid(order);

        OrderItem item = new OrderItem();
        item.setOrderId(order.getId());
        item.setProductId(greens.getId());
        item.setProductName(greens.getName());
        item.setUnitPriceCent(greens.getPriceCent());
        item.setQuantity(1);
        item.setSubtotalCent(greens.getPriceCent());
        orderItems.save(item);

        Order pending = new Order();
        pending.setTenantId(tenant.getId());
        pending.setMemberId(m2.getId());
        pending.setOrderNo("NT202611270002");
        pending.setStatus("PENDING");
        pending.setPaymentMode("MOCK");
        pending.setGoodsAmountCent(2980L);
        pending.setPayAmountCent(2980L);
        orders.save(pending);

        OrderItem pendingItem = new OrderItem();
        pendingItem.setOrderId(pending.getId());
        pendingItem.setProductId(eggs.getId());
        pendingItem.setProductName(eggs.getName());
        pendingItem.setUnitPriceCent(eggs.getPriceCent());
        pendingItem.setQuantity(1);
        pendingItem.setSubtotalCent(eggs.getPriceCent());
        orderItems.save(pendingItem);

        ensurePlatformTenant();
    }

    private void ensureDemoPaymentLedger(Tenant tenant) {
        orders.findByTenantIdAndOrderNo(tenant.getId(), "NT202611270001")
                .filter(order -> order.getPaidAt() != null && order.getPayAmountCent() != null
                        && order.getPayAmountCent() > 0)
                .ifPresent(paymentLedger::onPaid);
    }

    private Product product(Long tenantId, Long categoryId, String name, String description,
                            Long priceCent, Long originalPriceCent, int stock) {
        Product product = new Product();
        product.setTenantId(tenantId);
        product.setCategoryId(categoryId);
        product.setName(name);
        product.setDescription(description);
        product.setPriceCent(priceCent);
        product.setOriginalPriceCent(originalPriceCent);
        product.setStock(stock);
        product.setSales(0);
        product.setOnSale(true);
        return product;
    }

    private void ensurePlatformTenant() {
        Tenant platform = tenants.findByCode("t-platform").orElseGet(() -> {
            Tenant created = new Tenant();
            created.setCode("t-platform");
            created.setName("平台运营");
            created.setStatus("ACTIVE");
            return tenants.save(created);
        });
        if (users.findByTenantIdAndUsername(platform.getId(), "platform").isEmpty()) {
            UserAccount platformAdmin = new UserAccount();
            platformAdmin.setTenantId(platform.getId());
            platformAdmin.setUsername("platform");
            platformAdmin.setDisplayName("平台管理员");
            platformAdmin.setRole("PLATFORM_ADMIN");
            platformAdmin.setStatus("ACTIVE");
            platformAdmin.setPasswordHash(passwordEncoder.encode(seedPassword("app.seed.platform-password",
                    "APP_SEED_PLATFORM_PASSWORD")));
            users.save(platformAdmin);
        }
    }

    private String seedPassword(String property, String environmentName) {
        String password = environment.getProperty(property, "");
        if (password.length() < 12 || "admin123".equals(password) || "platform123".equals(password)) {
            throw new IllegalStateException("演示账号密码必须通过 " + environmentName
                    + " 设置，且长度至少为 12 位");
        }
        return password;
    }

    private Member member(Long tenantId, String openid, String nickname, String phone,
                          long points, long spent, int orderCount) {
        Member member = new Member();
        member.setTenantId(tenantId);
        member.setOpenid(openid);
        member.setNickname(nickname);
        member.setPhone(phone);
        member.setPoints(points);
        member.setTotalSpentCent(spent);
        member.setOrderCount(orderCount);
        return member;
    }
}

