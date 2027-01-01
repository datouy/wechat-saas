package com.linlituan.saas.membership;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.common.NotificationRequested;
import com.linlituan.saas.risk.RiskControlService;
import com.linlituan.saas.coupon.CouponService;
import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import com.linlituan.saas.member.PointsLedgerEntry;
import com.linlituan.saas.member.PointsLedgerRepository;
import com.linlituan.saas.member.PrivacyConsentService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class MemberOperationsService {
    private static final Set<String> CAMPAIGN_CHANNELS = Set.of("IN_APP", "WECHAT", "SMS");
    private final MemberRepository members;
    private final MemberLevelRepository levels;
    private final MemberTagRepository tags;
    private final MemberTagLinkRepository links;
    private final PointsProductRepository pointsProducts;
    private final PointsRedemptionRepository redemptions;
    private final PointsLedgerRepository pointsLedger;
    private final MarketingCampaignRepository campaigns;
    private final MarketingMessageRepository messages;
    private final CouponService coupons;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;
    private final RiskControlService risk;
    private final PrivacyConsentService privacy;
    private final org.springframework.transaction.support.TransactionTemplate transactions;

    public MemberOperationsService(MemberRepository members, MemberLevelRepository levels,
                                   MemberTagRepository tags, MemberTagLinkRepository links,
                                   PointsProductRepository pointsProducts,
                                   PointsRedemptionRepository redemptions,
                                   PointsLedgerRepository pointsLedger,
                                   MarketingCampaignRepository campaigns,
                                   MarketingMessageRepository messages,
                                   CouponService coupons, ObjectMapper objectMapper,
                                   ApplicationEventPublisher events, RiskControlService risk,
                                   PrivacyConsentService privacy, org.springframework.transaction.PlatformTransactionManager manager) {
        this.members = members;
        this.levels = levels;
        this.tags = tags;
        this.links = links;
        this.pointsProducts = pointsProducts;
        this.redemptions = redemptions;
        this.pointsLedger = pointsLedger;
        this.campaigns = campaigns;
        this.messages = messages;
        this.coupons = coupons;
        this.objectMapper = objectMapper;
        this.events = events;
        this.risk = risk;
        this.privacy = privacy;
        this.transactions = new org.springframework.transaction.support.TransactionTemplate(manager);
    }

    public List<MemberLevel> levels(Long tenantId) {
        return levels.findByTenantIdOrderByMinSpentCentAscMinOrdersAsc(tenantId);
    }

    public MemberProfile memberProfile(Long tenantId, Long memberId) {
        Member member = members.findByIdAndTenantId(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        List<MemberLevel> enabled = levels.findByTenantIdAndEnabledTrueOrderByMinSpentCentAscMinOrdersAsc(tenantId);
        MemberLevel current = member.getLevelId() == null ? null : enabled.stream()
                .filter(level -> level.getId().equals(member.getLevelId())).findFirst().orElse(null);
        MemberLevel next = enabled.stream()
                .filter(level -> member.getTotalSpentCent() < level.getMinSpentCent()
                        || member.getOrderCount() < level.getMinOrders())
                .findFirst().orElse(null);
        List<Long> tagIds = links.findByTenantIdAndMemberId(tenantId, memberId).stream()
                .map(MemberTagLink::getTagId).toList();
        List<String> memberTags = tags.findAllById(tagIds).stream()
                .filter(tag -> tag.getTenantId().equals(tenantId)).map(MemberTag::getName).toList();
        return new MemberProfile(member.getId(), member.getNickname(), member.getPoints(), member.getGrowth(),
                member.getTotalSpentCent(), member.getOrderCount(), current, next,
                current == null ? List.of() : readBenefits(current.getBenefitsJson()), memberTags);
    }

    @Transactional
    public MemberLevel saveLevel(Long tenantId, Long id, LevelRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "等级内容不能为空");
        MemberLevel level = id == null ? new MemberLevel() : levels.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "LEVEL_NOT_FOUND", "会员等级不存在"));
        level.setTenantId(tenantId);
        level.setName(required(request.name(), "请输入等级名称"));
        level.setMinSpentCent(Math.max(0, value(request.minSpentCent())));
        level.setMinOrders(Math.max(0, request.minOrders() == null ? 0 : request.minOrders()));
        level.setPointsMultiplierBps(Math.max(10000, request.pointsMultiplierBps() == null
                ? 10000 : request.pointsMultiplierBps()));
        level.setDiscountBps(Math.min(10000, Math.max(1, request.discountBps() == null
                ? 10000 : request.discountBps())));
        level.setFreeShipping(Boolean.TRUE.equals(request.freeShipping()));
        level.setBenefitsJson(write(request.benefits()));
        level.setEnabled(request.enabled() == null || request.enabled());
        return levels.save(level);
    }

    public List<MemberTag> tags(Long tenantId) { return tags.findByTenantIdOrderByCreatedAtAsc(tenantId); }

    @Transactional
    public MemberTag saveTag(Long tenantId, TagRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "标签内容不能为空");
        MemberTag tag = new MemberTag();
        tag.setTenantId(tenantId);
        tag.setName(required(request.name(), "请输入标签名称"));
        tag.setColor(request.color());
        return tags.save(tag);
    }

    @Transactional
    public void assignTags(Long tenantId, Long memberId, List<Long> tagIds) {
        // Replacing a member's tag set deletes and reinserts unique links. Serialize those
        // operations per member so concurrent admin saves cannot collide or leave a mixed set.
        members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        for (MemberTagLink link : links.findByTenantIdAndMemberId(tenantId, memberId)) links.delete(link);
        if (tagIds != null) for (Long tagId : new LinkedHashSet<>(tagIds)) {
            if (tags.findByIdAndTenantId(tagId, tenantId).isEmpty()) continue;
            MemberTagLink link = new MemberTagLink();
            link.setTenantId(tenantId);
            link.setMemberId(memberId);
            link.setTagId(tagId);
            links.save(link);
        }
    }

    public List<PointsProduct> pointsProducts(Long tenantId, boolean enabledOnly) {
        return enabledOnly ? pointsProducts.findByTenantIdAndEnabledTrueOrderByPointsCostAsc(tenantId)
                : pointsProducts.findByTenantIdOrderByPointsCostAsc(tenantId);
    }

    @Transactional
    public PointsProduct savePointsProduct(Long tenantId, Long id, PointsProductRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "积分商品不能为空");
        PointsProduct product = id == null ? new PointsProduct() : pointsProducts.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "POINTS_PRODUCT_NOT_FOUND", "积分商品不存在"));
        product.setTenantId(tenantId);
        product.setName(required(request.name(), "请输入积分商品名称"));
        product.setImageUrl(request.imageUrl());
        product.setPointsCost(Math.max(1, request.pointsCost() == null ? 1 : request.pointsCost()));
        product.setStock(Math.max(0, request.stock() == null ? 0 : request.stock()));
        product.setEnabled(request.enabled() == null || request.enabled());
        return pointsProducts.save(product);
    }

    @Transactional
    public PointsRedemption redeem(Long tenantId, Long memberId, Long productId) {
        risk.check(tenantId, memberId, "POINTS_REDEEM", "POINTS_PRODUCT", String.valueOf(productId));
        PointsProduct product = pointsProducts.findForUpdate(productId, tenantId)
                .filter(PointsProduct::getEnabled)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "POINTS_PRODUCT_NOT_FOUND", "积分商品不可兑换"));
        if (product.getStock() <= 0) throw new ApiException(HttpStatus.CONFLICT, "POINTS_STOCK", "积分商品已兑完");
        Member member = members.findByIdAndTenantIdForUpdate(memberId, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        if (member.getPoints() < product.getPointsCost()) {
            throw new ApiException(HttpStatus.CONFLICT, "POINTS_SHORTAGE", "积分不足");
        }
        member.setPoints(member.getPoints() - product.getPointsCost());
        members.save(member);
        product.setStock(product.getStock() - 1);
        pointsProducts.save(product);
        PointsLedgerEntry entry = new PointsLedgerEntry();
        entry.setTenantId(tenantId);
        entry.setMemberId(memberId);
        entry.setChangeAmount(-product.getPointsCost());
        entry.setReason("积分兑换：" + product.getName());
        entry.setRefId("POINTS-" + productId);
        pointsLedger.save(entry);
        PointsRedemption redemption = new PointsRedemption();
        redemption.setTenantId(tenantId);
        redemption.setMemberId(memberId);
        redemption.setProductId(productId);
        redemption.setPointsCost(product.getPointsCost());
        return redemptions.save(redemption);
    }

    public List<PointsRedemption> myRedemptions(Long tenantId, Long memberId) {
        return redemptions.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId);
    }

    public List<MarketingCampaign> campaigns(Long tenantId) {
        return campaigns.findByTenantIdOrderByCreatedAtDesc(tenantId);
    }

    @Transactional
    public MarketingCampaign saveCampaign(Long tenantId, CampaignRequest request) {
        if (request == null) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "营销活动不能为空");
        MarketingCampaign campaign = new MarketingCampaign();
        campaign.setTenantId(tenantId);
        campaign.setName(required(request.name(), "请输入活动名称"));
        campaign.setAudienceType(normalizeAudience(request.audienceType()));
        campaign.setLevelId(request.levelId());
        campaign.setTagId(request.tagId());
        campaign.setMinOrders(Math.max(0, request.minOrders() == null ? 0 : request.minOrders()));
        campaign.setCouponTemplateId(request.couponTemplateId());
        campaign.setMessageTitle(required(request.messageTitle(), "请输入消息标题"));
        campaign.setMessageContent(required(request.messageContent(), "请输入消息内容"));
        campaign.setChannelsJson(writeChannels(request.channels()));
        campaign.setStatus("DRAFT");
        return campaigns.save(campaign);
    }

    public int audienceCount(Long tenantId, MarketingCampaign campaign) {
        return Math.toIntExact(members.countCampaignAudience(tenantId, campaign.getAudienceType(),
                campaign.getLevelId(), campaign.getTagId(), campaign.getMinOrders()));
    }

    @Transactional
    public MarketingCampaign sendCampaign(Long tenantId, Long id) {
        MarketingCampaign campaign = campaigns.findById(id)
                .filter(item -> item.getTenantId().equals(tenantId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "CAMPAIGN_NOT_FOUND", "营销活动不存在"));
        if ("SENT".equals(campaign.getStatus()) || "SENDING".equals(campaign.getStatus())) return campaign;
        campaign.setStatus("SENDING");
        return campaigns.save(campaign);
    }

    @Transactional
    public boolean sendCampaignBatch(Long tenantId, Long id) {
        MarketingCampaign campaign = campaigns.findForUpdate(id, tenantId).orElse(null);
        if (campaign == null || !"SENDING".equals(campaign.getStatus())) return false;
        List<Member> audience = audiencePage(tenantId, campaign);
        if (audience.isEmpty()) {
            campaign.setRecipientCount(Math.toIntExact(messages.countByTenantIdAndCampaignId(tenantId, id)));
            campaign.setStatus("SENT"); campaign.setSentAt(Instant.now()); campaigns.save(campaign);
            return false;
        }
        int delivered = campaign.getRecipientCount();
        List<String> channels = readChannels(campaign.getChannelsJson());
        for (Member member : audience) {
            if (messages.existsByTenantIdAndCampaignIdAndMemberId(tenantId, id, member.getId())) continue;
            if (!privacy.allows(tenantId, member.getId(), "marketing")) continue;
            delivered++;
            MarketingMessage message = new MarketingMessage();
            message.setTenantId(tenantId);
            message.setMemberId(member.getId());
            message.setCampaignId(campaign.getId());
            message.setTitle(campaign.getMessageTitle());
            message.setContent(campaign.getMessageContent());
            messages.save(message);
            NotificationRequested notification = new NotificationRequested(tenantId, member.getId(), "marketingCampaign",
                    campaign.getMessageTitle(), campaign.getMessageContent(), "pages/membership/membership",
                    channels);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    try { events.publishEvent(notification); }
                    catch (Exception ignored) { /* The marketing message remains available in-app. */ }
                }
            });
            if (campaign.getCouponTemplateId() != null) {
                try { coupons.claim(tenantId, campaign.getCouponTemplateId(), member.getId()); }
                catch (ApiException ex) {
                    if (!Set.of("COUPON_LIMIT", "COUPON_DISABLED").contains(ex.getCode())) throw ex;
                }
            }
        }
        campaign.setRecipientCount(delivered);
        campaigns.save(campaign);
        return true;
    }

    public List<MarketingMessage> messages(Long tenantId, Long memberId) {
        return messages.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId);
    }

    public List<MarketingMessage> messages(Long tenantId, Long memberId, int page, int size) {
        return messages.findByTenantIdAndMemberIdOrderByCreatedAtDesc(tenantId, memberId,
                org.springframework.data.domain.PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size))));
    }

    private List<Member> audience(Long tenantId, MarketingCampaign campaign) {
        List<Member> rows;
        if ("LEVEL".equals(campaign.getAudienceType()) && campaign.getLevelId() != null) {
            rows = members.findByTenantIdAndLevelId(tenantId, campaign.getLevelId());
        } else if ("TAG".equals(campaign.getAudienceType()) && campaign.getTagId() != null) {
            Set<Long> ids = new LinkedHashSet<>();
            links.findByTenantIdAndTagId(tenantId, campaign.getTagId()).forEach(link -> ids.add(link.getMemberId()));
            rows = members.findByIdInAndTenantId(ids, tenantId);
        } else {
            rows = members.findByTenantId(tenantId);
        }
        if ("REPURCHASE".equals(campaign.getAudienceType())) {
            rows = rows.stream().filter(member -> member.getOrderCount() >= Math.max(2, campaign.getMinOrders())).toList();
        }
        return rows;
    }

    private List<Member> audiencePage(Long tenantId, MarketingCampaign campaign) {
        long afterId = campaign.getLastMemberId() == null ? 0 : campaign.getLastMemberId();
        var page = org.springframework.data.domain.PageRequest.of(0, 100);
        List<Member> rows;
        if ("TAG".equals(campaign.getAudienceType()) && campaign.getTagId() != null) {
            rows = members.findCampaignTagAudience(tenantId, campaign.getTagId(), afterId, page);
        } else {
            Integer minOrders = "REPURCHASE".equals(campaign.getAudienceType()) ? Math.max(2, campaign.getMinOrders()) : null;
            Long levelId = "LEVEL".equals(campaign.getAudienceType()) ? campaign.getLevelId() : null;
            rows = members.findCampaignAudience(tenantId, levelId, minOrders, afterId, page);
        }
        if (!rows.isEmpty()) campaign.setLastMemberId(rows.get(rows.size() - 1).getId());
        return rows;
    }

    private String normalizeAudience(String value) {
        String type = value == null ? "ALL" : value.toUpperCase();
        if (!Set.of("ALL", "LEVEL", "TAG", "REPURCHASE").contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "AUDIENCE_TYPE", "目标人群类型无效");
        }
        return type;
    }

    private String required(String value, String message) {
        if (value == null || value.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", message);
        return value.trim();
    }

    private long value(Long value) { return value == null ? 0L : value; }

    private String write(List<String> values) {
        try { return objectMapper.writeValueAsString(values == null ? List.of() : values); }
        catch (Exception ex) { return "[]"; }
    }

    private String writeChannels(List<String> values) {
        List<String> cleaned = values == null ? List.of("IN_APP") : values.stream()
                .map(value -> value == null ? "" : value.trim().toUpperCase())
                .filter(CAMPAIGN_CHANNELS::contains).distinct().toList();
        return write(cleaned.isEmpty() ? List.of("IN_APP") : cleaned);
    }

    private List<String> readChannels(String value) {
        try {
            List<String> parsed = objectMapper.readValue(value == null || value.isBlank() ? "[]" : value,
                    new TypeReference<List<String>>() {}).stream()
                    .filter(CAMPAIGN_CHANNELS::contains).distinct().toList();
            return parsed.isEmpty() ? List.of("IN_APP") : parsed;
        } catch (Exception ex) {
            return List.of("IN_APP");
        }
    }

    private List<String> readBenefits(String json) {
        try { return objectMapper.readValue(json == null ? "[]" : json, new TypeReference<>() {}); }
        catch (Exception ex) { return List.of(); }
    }

    public record LevelRequest(String name, Long minSpentCent, Integer minOrders,
                               Integer pointsMultiplierBps, Integer discountBps,
                               Boolean freeShipping, List<String> benefits, Boolean enabled) { }
    public record TagRequest(String name, String color) { }
    public record PointsProductRequest(String name, String imageUrl, Long pointsCost,
                                       Integer stock, Boolean enabled) { }
    public record CampaignRequest(String name, String audienceType, Long levelId, Long tagId,
                                  Integer minOrders, Long couponTemplateId, String messageTitle,
                                  String messageContent, List<String> channels) { }
    public record MemberProfile(Long id, String nickname, Long points, Long growth,
                                Long totalSpentCent, Integer orderCount, MemberLevel level,
                                MemberLevel nextLevel, List<String> benefits, List<String> tags) { }
}
