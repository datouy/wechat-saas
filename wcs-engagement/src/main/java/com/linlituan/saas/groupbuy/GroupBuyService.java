package com.linlituan.saas.groupbuy;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.order.GroupBuyPricingPort;
import com.linlituan.saas.product.Product;
import com.linlituan.saas.product.ProductRepository;
import com.linlituan.saas.product.ProductSku;
import com.linlituan.saas.product.ProductSkuRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class GroupBuyService implements GroupBuyPricingPort {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final GroupBuyRepository groups;
    private final GroupBuySessionRepository sessions;
    private final GroupBuySessionMemberRepository sessionMembers;
    private final ProductRepository products;
    private final ProductSkuRepository skus;
    private final MemberRepository members;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();

    public GroupBuyService(GroupBuyRepository groups, GroupBuySessionRepository sessions,
                           GroupBuySessionMemberRepository sessionMembers, ProductRepository products,
                           ProductSkuRepository skus, MemberRepository members, AuditService audit) {
        this.groups = groups;
        this.sessions = sessions;
        this.sessionMembers = sessionMembers;
        this.products = products;
        this.skus = skus;
        this.members = members;
        this.audit = audit;
    }

    @Transactional
    public GroupBuy create(Long tenantId, GroupBuyDtos.CreateRequest request) {
        Product product = products.findByIdAndTenantId(request.productId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "商品不存在"));
        ProductSku sku = resolveActivitySku(tenantId, product, request.skuId());
        if (request.groupPriceCent() > sku.getPriceCent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_PRICE", "团购价不能高于 SKU 售价");
        }
        int min = Math.max(2, request.minParticipants() == null ? 2 : request.minParticipants());
        int max = Math.max(min, request.maxParticipants() == null ? 100 : request.maxParticipants());
        Instant endAt = request.endAt() == null ? Instant.now().plus(24, ChronoUnit.HOURS) : request.endAt();
        if (!endAt.isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_END", "团购截止时间必须晚于当前时间");
        }
        GroupBuy group = new GroupBuy();
        group.setTenantId(tenantId);
        group.setProductId(product.getId());
        group.setSkuId(sku.getId());
        group.setTitle(request.title().trim());
        group.setDescription(trim(request.description(), 500));
        group.setCoverImageUrl(trim(request.coverImageUrl(), 500));
        group.setGroupPriceCent(request.groupPriceCent());
        group.setMinParticipants(min);
        group.setMaxParticipants(max);
        group.setMaxPerMember(Math.max(1,
                request.maxPerMember() == null ? 1 : request.maxPerMember()));
        group.setSessionExpireMinutes(Math.max(1,
                request.sessionExpireMinutes() == null ? 1440 : request.sessionExpireMinutes()));
        group.setStatus("ACTIVE");
        group.setStartAt(Instant.now());
        group.setEndAt(endAt);
        groups.save(group);
        audit.record("groupbuy.create", "group-buy", String.valueOf(group.getId()),
                Map.of("title", group.getTitle(), "productId", product.getId(), "skuId", sku.getId(),
                        "groupPriceCent", group.getGroupPriceCent()));
        return group;
    }

    public List<GroupBuyDtos.View> list(Long tenantId, String status, Long currentMemberId) {
        List<GroupBuy> list = status == null || status.isBlank()
                ? groups.findByTenantIdOrderByCreatedAtDesc(tenantId)
                : groups.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status.toUpperCase());
        Map<Long, Product> productMap = new HashMap<>();
        products.findByIdInAndTenantId(list.stream().map(GroupBuy::getProductId).toList(), tenantId)
                .forEach(product -> productMap.put(product.getId(), product));
        Map<Long, ProductSku> skuMap = new HashMap<>();
        skus.findByTenantIdAndProductIdIn(list.stream().map(GroupBuy::getProductId).distinct().toList(), tenantId)
                .forEach(sku -> skuMap.put(sku.getId(), sku));
        return list.stream().map(group -> toView(tenantId, group, productMap.get(group.getProductId()),
                skuMap.get(group.getSkuId()), currentMemberId)).toList();
    }

    public GroupBuyDtos.View get(Long tenantId, Long id, Long currentMemberId) {
        GroupBuy group = require(tenantId, id);
        Product product = products.findByIdAndTenantId(group.getProductId(), tenantId).orElse(null);
        ProductSku sku = group.getSkuId() == null ? null
                : skus.findByIdAndTenantIdAndProductId(group.getSkuId(), tenantId, group.getProductId()).orElse(null);
        return toView(tenantId, group, product, sku, currentMemberId);
    }

    @Transactional
    public GroupBuyDtos.View update(Long tenantId, Long id, GroupBuyDtos.UpdateRequest request) {
        GroupBuy group = groups.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团购活动不存在"));
        if (Set.of("CANCELLED", "CLOSED").contains(group.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "GROUP_CLOSED", "已结束的团购不能修改");
        }
        if (request.title() != null) group.setTitle(request.title().trim());
        if (request.endAt() != null) {
            if (!request.endAt().isAfter(Instant.now())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_END", "新的截止时间必须晚于当前时间");
            }
            group.setEndAt(request.endAt());
        }
        if (request.extendHours() != null) {
            Instant base = group.getEndAt().isAfter(Instant.now()) ? group.getEndAt() : Instant.now();
            group.setEndAt(base.plus(Math.max(1, request.extendHours()), ChronoUnit.HOURS));
        }
        if (request.maxParticipants() != null) {
            group.setMaxParticipants(Math.max(group.getMinParticipants(), request.maxParticipants()));
        }
        groups.save(group);
        audit.record("groupbuy.update", "group-buy", String.valueOf(id),
                Map.of("title", group.getTitle(), "endAt", group.getEndAt().toString(),
                        "maxParticipants", group.getMaxParticipants()));
        return get(tenantId, id, null);
    }

    @Transactional
    public GroupBuyDtos.SessionView startSession(Long tenantId, Long activityId, Long memberId) {
        GroupBuy group = groups.findByIdAndTenantIdForUpdate(activityId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团购活动不存在"));
        validateActivityOpen(group);
        GroupBuySessionMember existing = sessionMembers
                .findByTenantIdAndActivityIdAndMemberId(tenantId, activityId, memberId).orElse(null);
        if (existing != null && ("PAID".equals(existing.getPaymentStatus()) || existing.getOrderId() != null)) {
            return sessionView(tenantId, requireSession(tenantId, existing.getSessionId()), memberId);
        }

        GroupBuySession session = new GroupBuySession();
        session.setTenantId(tenantId);
        session.setActivityId(group.getId());
        session.setInviteCode(inviteCode(tenantId));
        session.setLeaderMemberId(memberId);
        session.setStatus("OPEN");
        session.setRequiredParticipants(group.getMinParticipants());
        session.setMaxParticipants(group.getMaxParticipants());
        session.setEndAt(min(group.getEndAt(), Instant.now().plus(group.getSessionExpireMinutes(), ChronoUnit.MINUTES)));
        sessions.save(session);

        GroupBuySessionMember member = existing == null ? new GroupBuySessionMember() : existing;
        member.setTenantId(tenantId);
        member.setActivityId(group.getId());
        member.setSessionId(session.getId());
        member.setMemberId(memberId);
        member.setRole("LEADER");
        member.setPaymentStatus("PENDING");
        member.setOrderId(null);
        member.setOrderNo(null);
        member.setPaidAt(null);
        member.setRefundedAt(null);
        sessionMembers.save(member);
        audit.record("groupbuy.session.start", "group-session", String.valueOf(session.getId()),
                Map.of("activityId", activityId, "inviteCode", session.getInviteCode()));
        return sessionView(tenantId, session, memberId);
    }

    @Transactional
    public GroupBuyDtos.SessionView joinSession(Long tenantId, Long sessionId, Long memberId) {
        GroupBuySession initial = sessions.findByTenantIdAndId(tenantId, sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "团次不存在"));
        // Every participant mutation for one activity takes the group row first. Different
        // sessions then serialize on the same parent and cannot race the per-member unique key.
        GroupBuy group = groups.findByIdAndTenantIdForUpdate(initial.getActivityId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团购活动不存在"));
        GroupBuySession session = sessions.findForUpdate(tenantId, sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "团次不存在"));
        if (!"OPEN".equals(session.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_CLOSED", "该团次已结束");
        }
        if (!session.getEndAt().isAfter(Instant.now()) || !group.getEndAt().isAfter(Instant.now())) {
            session.setStatus("FAILED");
            sessions.save(session);
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_EXPIRED", "该团次已超时");
        }
        GroupBuySessionMember existing = sessionMembers
                .findForUpdateByActivityAndMember(tenantId, group.getId(), memberId).orElse(null);
        if (existing != null) {
            if (existing.getOrderId() != null || "PAID".equals(existing.getPaymentStatus())) {
                if (existing.getSessionId().equals(sessionId)) return sessionView(tenantId, session, memberId);
                throw new ApiException(HttpStatus.CONFLICT, "GROUP_ALREADY_JOINED", "同一活动每人限参与一个团次");
            }
            // A stale join without an order must not hold a seat.
        }
        long joined = occupiedSeats(sessionMembers.findForUpdateBySession(tenantId, sessionId), null);
        if (joined >= session.getMaxParticipants()) {
            throw new ApiException(HttpStatus.CONFLICT, "GROUP_FULL", "团次人数已满");
        }
        GroupBuySessionMember member = existing == null ? new GroupBuySessionMember() : existing;
        member.setTenantId(tenantId);
        member.setActivityId(group.getId());
        member.setSessionId(session.getId());
        member.setMemberId(memberId);
        member.setRole("MEMBER");
        member.setPaymentStatus("PENDING");
        member.setOrderId(null);
        member.setOrderNo(null);
        member.setPaidAt(null);
        member.setRefundedAt(null);
        sessionMembers.save(member);
        audit.record("groupbuy.session.join", "group-session", String.valueOf(sessionId),
                Map.of("activityId", group.getId(), "memberId", memberId));
        return sessionView(tenantId, session, memberId);
    }

    public GroupBuyDtos.SessionView joinByInvite(Long tenantId, String inviteCode, Long memberId) {
        GroupBuySession session = sessions.findByTenantIdAndInviteCode(tenantId, inviteCode.toUpperCase())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "INVITE_NOT_FOUND", "邀请码无效"));
        return joinSession(tenantId, session.getId(), memberId);
    }

    @Transactional
    public GroupBuyDtos.View cancel(Long tenantId, Long id) {
        GroupBuy group = groups.findByIdAndTenantIdForUpdate(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团购活动不存在"));
        group.setStatus("CANCELLED");
        groups.save(group);
        audit.record("groupbuy.cancel", "group-buy", String.valueOf(id), Map.of("title", group.getTitle()));
        return get(tenantId, id, null);
    }

    @Override
    @Transactional
    public Quote quote(Long tenantId, Long groupBuyId, Long sessionId, Long memberId,
                       Long productId, Long skuId) {
        GroupBuy group = groups.findByIdAndTenantIdForUpdate(groupBuyId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团购活动不存在"));
        validateActivityOpen(group);
        GroupBuySessionMember member = sessionMembers
                .findByTenantIdAndActivityIdAndMemberId(tenantId, groupBuyId, memberId)
                .orElse(null);
        // A session started/joined without an order should count as an implicit reservation; create on attach.
        if (member == null) {
            long sessionIdToUse = sessionId != null ? sessionId : 0L;
            GroupBuySession session = sessions.findForUpdate(tenantId, sessionIdToUse)
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "GROUP_NOT_JOINED", "请先参加团次"));
            if (!"OPEN".equals(session.getStatus())) {
                throw new ApiException(HttpStatus.CONFLICT, "SESSION_CLOSED", "团次已结束或超时");
            }
            member = new GroupBuySessionMember();
            member.setTenantId(tenantId);
            member.setActivityId(groupBuyId);
            member.setSessionId(session.getId());
            member.setMemberId(memberId);
            member.setRole("MEMBER");
            member.setPaymentStatus("PENDING");
            member.setJoinedAt(java.time.Instant.now());
            member = sessionMembers.saveAndFlush(member);
        } else if (member.getOrderId() != null || "PAID".equals(member.getPaymentStatus())) {
            // Already attached; fall through to order existence check below.
        } else {
            // Re-bind this member to the requested session before quoting (they clicked join elsewhere).
            if (sessionId != null && !sessionId.equals(member.getSessionId())) {
                GroupBuySession target = sessions.findForUpdate(tenantId, sessionId)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "团次不存在"));
                if (!"OPEN".equals(target.getStatus()) || !target.getEndAt().isAfter(Instant.now())) {
                    throw new ApiException(HttpStatus.CONFLICT, "SESSION_EXPIRED", "该团次已结束或超时");
                }
                long joined = occupiedSeats(sessionMembers.findForUpdateBySession(tenantId, sessionId), null);
                if (joined >= target.getMaxParticipants()) {
                    throw new ApiException(HttpStatus.CONFLICT, "GROUP_FULL", "团次人数已满");
                }
                member.setSessionId(sessionId);
            }
        }
        if (sessionId != null && !sessionId.equals(member.getSessionId())) {
            member.setSessionId(sessionId);
        }
        GroupBuySession session = requireSession(tenantId, member.getSessionId());
        if (!"OPEN".equals(session.getStatus()) || !session.getEndAt().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_CLOSED", "团次已结束或超时");
        }
        if (member.getOrderId() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "GROUP_ORDER_EXISTS", "每人每个活动限购一次");
        }
        // Verify target session capacity excluding our own stale reservation.
        long occupied = occupiedSeats(sessionMembers.findForUpdateBySession(tenantId, session.getId()), member.getId());
        if (occupied >= session.getMaxParticipants()) {
            throw new ApiException(HttpStatus.CONFLICT, "GROUP_FULL", "团次人数已满");
        }
        if (!group.getProductId().equals(productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_PRODUCT", "团购商品与订单商品不一致");
        }
        Long requiredSku = group.getSkuId();
        ProductSku selected = skuId == null
                ? skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(tenantId, productId)
                        .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "SKU_REQUIRED", "团购商品没有可用规格"))
                : skus.findByIdAndTenantIdAndProductId(skuId, tenantId, productId)
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SKU_INVALID", "商品规格不存在"));
        if (requiredSku != null && !requiredSku.equals(selected.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_SKU", "团购 SKU 与订单 SKU 不一致");
        }
        return new Quote(group.getId(), session.getId(), group.getProductId(), selected.getId(),
                group.getGroupPriceCent());
    }

    @Override
    @Transactional
    public void attachOrder(Long tenantId, Long groupBuyId, Long sessionId, Long memberId,
                            Long orderId, String orderNo) {
        GroupBuySessionMember member = sessionMembers
                .findByTenantIdAndActivityIdAndMemberId(tenantId, groupBuyId, memberId)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "GROUP_NOT_JOINED", "请先参加团次"));
        if (sessionId != null && !sessionId.equals(member.getSessionId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROUP_SESSION", "团次不一致");
        }
        if (member.getOrderId() != null && !member.getOrderId().equals(orderId)) {
            throw new ApiException(HttpStatus.CONFLICT, "GROUP_ORDER_EXISTS", "每人每个活动限购一次");
        }
        member.setOrderId(orderId);
        member.setOrderNo(orderNo);
        sessionMembers.save(member);
    }

    private long occupiedSeats(List<GroupBuySessionMember> rows, Long excludeMemberId) {
        return rows.stream()
                .filter(item -> excludeMemberId == null || !excludeMemberId.equals(item.getMemberId()))
                .filter(item -> "PAID".equals(item.getPaymentStatus())
                        || "PENDING".equals(item.getPaymentStatus()) && item.getOrderId() != null)
                .count();
    }

    private void validateActivityOpen(GroupBuy group) {
        if (Set.of("CANCELLED", "CLOSED").contains(group.getStatus())
                || !group.getEndAt().isAfter(Instant.now())) {
            throw new ApiException(HttpStatus.CONFLICT, "GROUP_CLOSED", "团购活动已结束");
        }
    }

    private GroupBuyDtos.View toView(Long tenantId, GroupBuy group, Product product, ProductSku sku,
                                     Long currentMemberId) {
        List<GroupBuyDtos.SessionView> sessionViews = sessions
                .findByTenantIdAndActivityIdOrderByCreatedAtDesc(tenantId, group.getId()).stream()
                .limit(20).map(session -> sessionView(tenantId, session, currentMemberId)).toList();
        long participants = sessionViews.stream().mapToLong(GroupBuyDtos.SessionView::paidCount).sum();
        String effectiveStatus = group.getEndAt().isAfter(Instant.now()) ? group.getStatus() : "CLOSED";
        return new GroupBuyDtos.View(group.getId(), group.getProductId(), group.getSkuId(),
                product == null ? "" : product.getName(), sku == null ? "默认规格" : sku.getSpecName(),
                group.getTitle(), group.getDescription(), group.getCoverImageUrl(), group.getGroupPriceCent(),
                group.getMinParticipants(), group.getMaxParticipants(), group.getMaxPerMember(),
                group.getSessionExpireMinutes(), effectiveStatus, group.getStartAt(), group.getEndAt(),
                group.getSuccessAt(), participants, Math.max(0, group.getMinParticipants() - participants),
                group.getCreatedAt(), sessionViews);
    }

    private GroupBuyDtos.SessionView sessionView(Long tenantId, GroupBuySession session, Long currentMemberId) {
        GroupBuy group = require(tenantId, session.getActivityId());
        Member leader = members.findByIdAndTenantId(session.getLeaderMemberId(), tenantId).orElse(null);
        long paid = sessionMembers.countByTenantIdAndSessionIdAndPaymentStatus(tenantId, session.getId(), "PAID");
        long pending = sessionMembers.findByTenantIdAndSessionIdAndPaymentStatus(tenantId, session.getId(), "PENDING")
                .stream().filter(item -> item.getOrderId() != null).count();
        GroupBuySessionMember mine = currentMemberId == null ? null
                : sessionMembers.findByTenantIdAndSessionIdAndMemberId(tenantId, session.getId(), currentMemberId)
                        .orElse(null);
        String effective = "OPEN".equals(session.getStatus()) && !session.getEndAt().isAfter(Instant.now())
                ? "FAILED" : session.getStatus();
        return new GroupBuyDtos.SessionView(session.getId(), session.getActivityId(), group.getTitle(),
                group.getProductId(), group.getSkuId(), session.getInviteCode(), session.getLeaderMemberId(),
                leader == null ? "团长" : leader.getNickname(), effective, session.getRequiredParticipants(),
                session.getMaxParticipants(), paid, pending, Math.max(0, session.getRequiredParticipants() - paid),
                session.getEndAt(), session.getSuccessAt(), session.getCreatedAt(), currentMemberId,
                mine == null ? null : mine.getPaymentStatus(), mine == null ? null : mine.getOrderId());
    }

    private GroupBuy require(Long tenantId, Long id) {
        return groups.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团购活动不存在"));
    }

    private GroupBuySession requireSession(Long tenantId, Long id) {
        return sessions.findByTenantIdAndId(tenantId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "团次不存在"));
    }

    private ProductSku resolveActivitySku(Long tenantId, Product product, Long skuId) {
        return skuId == null
                ? skus.findFirstByTenantIdAndProductIdAndEnabledTrueOrderByIdAsc(tenantId, product.getId())
                        .orElseGet(() -> createDefaultSku(product))
                : skus.findByIdAndTenantIdAndProductId(skuId, tenantId, product.getId())
                        .filter(sku -> Boolean.TRUE.equals(sku.getEnabled()))
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "SKU_INVALID", "商品规格不存在或已停用"));
    }

    private ProductSku createDefaultSku(Product product) {
        ProductSku sku = new ProductSku();
        sku.setTenantId(product.getTenantId());
        sku.setProductId(product.getId());
        sku.setSkuCode("DEFAULT-" + product.getId());
        sku.setSpecJson("{}");
        sku.setSpecName("默认规格");
        sku.setPriceCent(product.getPriceCent());
        sku.setOriginalPriceCent(product.getOriginalPriceCent());
        sku.setStock(product.getStock());
        sku.setSales(product.getSales());
        sku.setImageUrl(product.getImageUrl());
        sku.setEnabled(true);
        return skus.saveAndFlush(sku);
    }

    private String inviteCode(Long tenantId) {
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < 12; i++) code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            if (sessions.findByTenantIdAndInviteCode(tenantId, code.toString()).isEmpty()) return code.toString();
        }
        throw new IllegalStateException("Unable to allocate group invite code");
    }

    private Instant min(Instant left, Instant right) {
        return left.isBefore(right) ? left : right;
    }

    private String trim(String value, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
