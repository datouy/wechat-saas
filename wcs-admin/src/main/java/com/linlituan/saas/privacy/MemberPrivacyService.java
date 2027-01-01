package com.linlituan.saas.privacy;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.content.AssetService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.security.AccessStateCache;
import com.linlituan.saas.security.SensitiveFieldCipher;
import com.linlituan.saas.security.TenantContext;
import com.linlituan.saas.tenant.TenantScoped;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Implements the member-facing data access and account closure rights.
 * Financial and order records stay for statutory accounting and dispute handling,
 * while personal fields are irreversibly scrubbed.
 */
@Service
public class MemberPrivacyService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final AccessStateCache accessCache;
    private final AuditService audit;
    private final AssetService assets;

    public MemberPrivacyService(JdbcTemplate jdbc, ObjectMapper objectMapper, AccessStateCache accessCache,
                                AuditService audit, AssetService assets) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.accessCache = accessCache;
        this.audit = audit;
        this.assets = assets;
    }

    public Map<String, Object> export(Long tenantId, Long memberId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("exportedAt", Instant.now());
        result.put("notice", "以下为本系统内与你账号直接关联的数据副本。依法必须留存且已匿名化的财务、交易凭证不在删除范围内。");
        result.put("profile", one("select id, nickname, phone, points, total_spent_cent, order_count, growth, level_id, created_at, closed_at "
                + "from saas_members where tenant_id = ? and id = ?", tenantId, memberId));
        result.put("privacyConsents", rows("select policy_version, scopes_json, status, granted_at, revoked_at, created_at "
                + "from saas_privacy_consents where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("addresses", rows("select receiver_name, phone, province, city, district, detail, is_default, created_at "
                + "from saas_member_addresses where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("orders", rows("select order_no, status, payment_mode, goods_amount_cent, shipping_fee_cent, pay_amount_cent, "
                + "refunded_amount_cent, delivery_type, receiver_name, receiver_phone, delivery_address, remark, created_at, paid_at "
                + "from saas_orders where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("orderItems", rows("select oi.order_id, oi.product_name, oi.sku_name, oi.unit_price_cent, oi.quantity, oi.subtotal_cent "
                + "from saas_order_items oi join saas_orders o on o.id = oi.order_id "
                + "where o.tenant_id = ? and o.member_id = ? order by oi.id", tenantId, memberId));
        result.put("refunds", rows("select r.refund_no, r.order_id, r.amount_cent, r.reason, r.status, r.created_at "
                + "from saas_order_refunds r join saas_orders o on o.id = r.order_id "
                + "where o.tenant_id = ? and o.member_id = ? order by r.created_at desc", tenantId, memberId));
        result.put("afterSales", rows("select order_id, request_type, reason, desired_amount_cent, status, handle_note, created_at, updated_at "
                + "from saas_after_sales where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("invoices", rows("select order_id, invoice_type, title, tax_no, email, status, invoice_no, issued_at, created_at "
                + "from saas_order_invoices where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("pointsLedger", rows("select change_amount, reason, ref_id, created_at "
                + "from saas_points_ledger where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("coupons", rows("select template_id, name, status, used_at, expire_at, created_at "
                + "from saas_coupons where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("reviews", rows("select product_id, rating, content, images_json, status, created_at "
                + "from saas_product_reviews where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("favorites", rows("select product_id, created_at from saas_product_favorites "
                + "where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("behaviorEvents", rows("select product_id, sku_id, event_type, quantity, created_at "
                + "from saas_product_behavior_events where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("appointments", rows("select service_name, appointment_date, slot, note, status, created_at "
                + "from saas_appointments where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("formSubmissions", rows("select form_id, answers_json, created_at from saas_form_submissions "
                + "where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        result.put("notifications", rows("select event_code, title, content, status, created_at, read_at "
                + "from saas_unified_notifications where tenant_id = ? and member_id = ? order by created_at desc", tenantId, memberId));
        audit.recordAsSystem(tenantId, "privacy.export", "member", String.valueOf(memberId),
                Map.of("sections", result.size() - 2));
        return result;
    }

    @Transactional
    public Map<String, Object> closeAccount(Long tenantId, Long memberId, String confirmation) {
        if (!"确认注销".equals(confirmation == null ? "" : confirmation.trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CLOSE_CONFIRMATION", "请输入“确认注销”后再提交");
        }
        Map<String, Object> member = one("select id, closed_at from saas_members where tenant_id = ? and id = ? for update",
                tenantId, memberId);
        if (member == null) throw new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在");
        if (member.get("closed_at") != null || member.get("CLOSED_AT") != null) {
            throw new ApiException(HttpStatus.CONFLICT, "MEMBER_CLOSED", "账号已注销，请勿重复操作");
        }

        deleteNotificationData(tenantId, memberId);
        jdbc.update("delete from saas_marketing_messages where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_cart_items where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_product_favorites where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_product_behavior_events where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_member_addresses where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_member_tag_links where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_form_submissions where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_service_messages where tenant_id = ? and conversation_id in "
                + "(select id from saas_service_conversations where tenant_id = ? and member_id = ?)", tenantId, tenantId, memberId);
        jdbc.update("delete from saas_service_conversations where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_privacy_consents where tenant_id = ? and member_id = ?", tenantId, memberId);
        List<Long> memberAssets = jdbc.queryForList(
                "select id from saas_assets where tenant_id = ? and member_id = ?", Long.class, tenantId, memberId);
        for (Long assetId : memberAssets) assets.delete(tenantId, assetId);
        jdbc.update("delete from saas_refresh_sessions where tenant_id = ? and principal_type = 'MEMBER' and principal_id = ?",
                tenantId, memberId);

        scrubRetainedRecords(tenantId, memberId);
        Timestamp now = Timestamp.from(Instant.now());
        String tombstone = "closed-" + memberId + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        jdbc.update("update saas_members set openid = ?, nickname = ?, phone = null, points = 0, growth = 0, level_id = null, "
                        + "closed_at = ? where tenant_id = ? and id = ?",
                tombstone, "已注销用户", now, tenantId, memberId);

        accessCache.evictMember(tenantId, memberId);
        accessCache.evictPrivacy(tenantId, memberId);
        audit.recordAsSystem(tenantId, "privacy.account.close", "member", String.valueOf(memberId),
                Map.of("closedAt", now.toInstant()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("closedAt", now.toInstant());
        result.put("message", "账号已注销。订单、退款、发票等依法留存的记录已去除姓名、电话和地址；后续使用原微信身份登录将创建新的匿名会员档案。");
        return result;
    }

    private void deleteNotificationData(Long tenantId, Long memberId) {
        String memberNotifications = "select id from saas_unified_notifications where tenant_id = ? and member_id = ?";
        jdbc.update("delete from saas_notification_deliveries where tenant_id = ? and notification_id in ("
                + memberNotifications + ")", tenantId, tenantId, memberId);
        jdbc.update("delete from saas_unified_notifications where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_notification_outbox where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("delete from saas_subscription_authorizations where tenant_id = ? and member_id = ?", tenantId, memberId);
    }

    private void scrubRetainedRecords(Long tenantId, Long memberId) {
        String encryptedTombstone = SensitiveFieldCipher.encrypt("已注销用户");
        String encryptedAfterSaleReason = SensitiveFieldCipher.encrypt("已因账号注销删除");
        jdbc.update("update saas_orders set remark = null, receiver_name = ?, receiver_phone = null, "
                        + "delivery_address = null, pickup_code = null where tenant_id = ? and member_id = ?",
                encryptedTombstone, tenantId, memberId);
        jdbc.update("update saas_order_invoices set title = ?, tax_no = null, email = null, download_url = null "
                        + "where tenant_id = ? and member_id = ?",
                "已注销用户", tenantId, memberId);
        jdbc.update("update saas_after_sales set reason = ?, evidence_json = '[]', handle_note = null, "
                        + "return_tracking_no = null, exchange_tracking_no = null where tenant_id = ? and member_id = ?",
                encryptedAfterSaleReason, tenantId, memberId);
        jdbc.update("update saas_order_refunds set reason = '已因账号注销删除' where tenant_id = ? "
                        + "and order_id in (select id from saas_orders where tenant_id = ? and member_id = ?)",
                tenantId, tenantId, memberId);
        // Quick-order requests can carry a free-form remark and an address reference even when the
        // request never became an order. Remove both as part of the same irreversibility promise.
        jdbc.update("update saas_seckill_order_requests set remark = null, address_id = null "
                        + "where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("update saas_product_reviews set content = ?, images_json = '[]' "
                        + "where tenant_id = ? and member_id = ?",
                "已因账号注销删除", tenantId, memberId);
        jdbc.update("update saas_appointments set note = null where tenant_id = ? and member_id = ?", tenantId, memberId);
        jdbc.update("update saas_leader_withdrawals set account_name = ?, account_no = '', bank_name = null "
                        + "where tenant_id = ? and member_id = ?",
                encryptedTombstone, tenantId, memberId);
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> result = jdbc.queryForList(sql, args);
        return result.isEmpty() ? null : normalize(result.get(0));
    }

    private List<Map<String, Object>> rows(String sql, Object... args) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : jdbc.queryForList(sql, args)) result.add(normalize(row));
        return result;
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(key.toLowerCase(java.util.Locale.ROOT), decrypt(value)));
        return result;
    }

    private Object decrypt(Object value) {
        if (value instanceof String text && text.startsWith("pii:v1:")) {
            try {
                return SensitiveFieldCipher.decrypt(text);
            } catch (IllegalStateException legacyPlaintext) {
                // Export raw JDBC through columns that the JPA converters would normally shield.
                // A malformed legacy prefix must not make the member's whole privacy export fail.
                return text;
            }
        }
        return value;
    }
}
