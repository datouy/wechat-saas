package com.linlituan.saas.order;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Filter;
import com.linlituan.saas.tenant.TenantScoped;
import com.linlituan.saas.security.SensitiveStringConverter;

import java.time.Instant;

@Entity
@Table(name = "saas_orders")
@Filter(name = "tenantBoundary", condition = "tenant_id = :tenantId")
@Getter
@Setter
@NoArgsConstructor
public class Order implements TenantScoped {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long memberId;

    @Column(nullable = false, unique = true, length = 40)
    private String orderNo;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false, length = 24)
    private String paymentMode;

    @Column(nullable = false)
    private Long goodsAmountCent;

    @Column(nullable = false)
    private Long payAmountCent;

    @Column(nullable = false)
    private Long shippingFeeCent = 0L;
    private Long shippingTemplateId;

    @Column(length = 32)
    private String pickupCode;
    private Instant pickupVerifiedAt;
    private Long pickupVerifiedBy;

    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 1024)
    private String remark;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "logistics_company", length = 50)
    private String logisticsCompany;

    @Column(name = "logistics_no", length = 64)
    private String logisticsNo;

    @Column(nullable = false)
    private Long refundedAmountCent = 0L;

    @Column(nullable = false)
    private Long refundProcessingAmountCent = 0L;

    @Column(length = 96)
    private String idempotencyKey;

    private Long couponId;

    @Column(nullable = false)
    private Long couponAmountCent = 0L;

    private Long groupBuyId;
    private Long groupBuySessionId;
    @Column(length = 24)
    private String marketingType;
    private Long marketingActivityId;
    @Column(nullable = false)
    private Long marketingDiscountCent = 0L;
    private Long memberLevelId;
    @Column(length = 60)
    private String memberLevelName;
    @Column(nullable = false)
    private Long memberDiscountCent = 0L;

    @Column(nullable = false, length = 24)
    private String deliveryType = "PICKUP";

    private Long pickupPointId;
    @Column(length = 80)
    private String pickupPointName;
    @Column(length = 255)
    private String pickupAddress;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 160)
    private String receiverName;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 128)
    private String receiverPhone;
    @Convert(converter = SensitiveStringConverter.class)
    @Column(length = 1024)
    private String deliveryAddress;
    private Long leaderId;

    private Long storeId;
    private Long warehouseId;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    private Instant paidAt;
    private Instant cancelledAt;
    private Instant latePaymentAt;
    private Instant paymentReconciledAt;
}

