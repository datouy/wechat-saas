package com.linlituan.saas.community;

import com.linlituan.saas.audit.AuditService;
import com.linlituan.saas.common.ApiException;
import com.linlituan.saas.member.MemberRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CommunityService {
    private final CommunityRepository communities;
    private final PickupPointRepository pickupPoints;
    private final LeaderRepository leaders;
    private final MemberRepository members;
    private final AuditService audit;

    public CommunityService(CommunityRepository communities, PickupPointRepository pickupPoints,
                            LeaderRepository leaders, MemberRepository members, AuditService audit) {
        this.communities = communities;
        this.pickupPoints = pickupPoints;
        this.leaders = leaders;
        this.members = members;
        this.audit = audit;
    }

    public List<CommunityDtos.CommunityView> communities(Long tenantId) {
        return communities.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(CommunityDtos.CommunityView::from).toList();
    }

    @Transactional
    public CommunityDtos.CommunityView createCommunity(Long tenantId, CommunityDtos.CommunityRequest request) {
        Community community = new Community();
        community.setTenantId(tenantId);
        apply(community, request);
        communities.save(community);
        audit.record("community.create", "community", String.valueOf(community.getId()),
                Map.of("name", community.getName()));
        return CommunityDtos.CommunityView.from(community);
    }

    @Transactional
    public CommunityDtos.CommunityView updateCommunity(Long tenantId, Long id,
                                                       CommunityDtos.CommunityRequest request) {
        Community community = communities.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "社区不存在"));
        apply(community, request);
        communities.save(community);
        audit.record("community.update", "community", String.valueOf(id), Map.of("name", community.getName()));
        return CommunityDtos.CommunityView.from(community);
    }

    public List<CommunityDtos.PickupPointView> pickupPoints(Long tenantId, boolean activeOnly) {
        List<PickupPoint> rows = activeOnly
                ? pickupPoints.findByTenantIdAndEnabledTrueOrderByCreatedAtDesc(tenantId)
                : pickupPoints.findByTenantIdOrderByCreatedAtDesc(tenantId);
        Map<Long, Community> communityMap = communities.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .collect(Collectors.toMap(Community::getId, Function.identity()));
        return rows.stream().map(item -> toView(item, communityMap.get(item.getCommunityId()))).toList();
    }

    @Transactional
    public CommunityDtos.PickupPointView createPickupPoint(Long tenantId, CommunityDtos.PickupPointRequest request) {
        Community community = requireCommunity(tenantId, request.communityId());
        PickupPoint point = new PickupPoint();
        point.setTenantId(tenantId);
        apply(point, request);
        pickupPoints.save(point);
        audit.record("pickup-point.create", "pickup-point", String.valueOf(point.getId()),
                Map.of("name", point.getName()));
        return toView(point, community);
    }

    @Transactional
    public CommunityDtos.PickupPointView updatePickupPoint(Long tenantId, Long id,
                                                           CommunityDtos.PickupPointRequest request) {
        PickupPoint point = pickupPoints.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "自提点不存在"));
        Community community = requireCommunity(tenantId, request.communityId());
        apply(point, request);
        pickupPoints.save(point);
        audit.record("pickup-point.update", "pickup-point", String.valueOf(id), Map.of("name", point.getName()));
        return toView(point, community);
    }

    public List<CommunityDtos.LeaderView> leaders(Long tenantId) {
        Map<Long, PickupPoint> pointMap = pickupPoints.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .collect(Collectors.toMap(PickupPoint::getId, Function.identity()));
        List<Leader> rows = leaders.findByTenantIdOrderByCreatedAtDesc(tenantId);
        Map<Long, String> memberNames = rows.isEmpty() ? Map.of()
                : members.findByIdInAndTenantId(rows.stream().map(Leader::getMemberId).collect(Collectors.toSet()), tenantId)
                .stream().collect(Collectors.toMap(com.linlituan.saas.member.Member::getId,
                        member -> member.getNickname() == null ? "未知会员" : member.getNickname()));
        return rows.stream().map(item -> {
            PickupPoint point = pointMap.get(item.getPickupPointId());
            String memberName = memberNames.getOrDefault(item.getMemberId(), "未知会员");
            return new CommunityDtos.LeaderView(item.getId(), item.getMemberId(), memberName,
                    item.getPickupPointId(), point == null ? "" : point.getName(),
                    item.getCommissionRateBps(), item.getStatus(), item.getCreatedAt());
        }).toList();
    }

    @Transactional
    public CommunityDtos.LeaderView createLeader(Long tenantId, CommunityDtos.LeaderRequest request) {
        validateLeaderRequest(tenantId, request);
        if (leaders.existsByTenantIdAndPickupPointIdAndStatus(tenantId, request.pickupPointId(), "ACTIVE")) {
            throw new ApiException(HttpStatus.CONFLICT, "LEADER_EXISTS", "该自提点已有有效团长");
        }
        Leader leader = new Leader();
        leader.setTenantId(tenantId);
        apply(leader, request);
        leaders.save(leader);
        audit.record("leader.create", "leader", String.valueOf(leader.getId()),
                Map.of("memberId", leader.getMemberId(), "pickupPointId", leader.getPickupPointId()));
        return leaders(tenantId).stream().filter(item -> item.id().equals(leader.getId())).findFirst().orElseThrow();
    }

    @Transactional
    public CommunityDtos.LeaderView updateLeader(Long tenantId, Long id, CommunityDtos.LeaderRequest request) {
        validateLeaderRequest(tenantId, request);
        Leader leader = leaders.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "团长不存在"));
        String nextStatus = request.status() == null || request.status().isBlank()
                ? "ACTIVE" : request.status().trim().toUpperCase(java.util.Locale.ROOT);
        if ("ACTIVE".equals(nextStatus) && leaders.existsByTenantIdAndPickupPointIdAndStatusAndIdNot(
                tenantId, request.pickupPointId(), "ACTIVE", id)) {
            throw new ApiException(HttpStatus.CONFLICT, "LEADER_EXISTS", "该自提点已有其他有效团长");
        }
        apply(leader, request);
        leaders.save(leader);
        audit.record("leader.update", "leader", String.valueOf(id), Map.of("status", leader.getStatus()));
        return leaders(tenantId).stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }

    private void validateLeaderRequest(Long tenantId, CommunityDtos.LeaderRequest request) {
        if (request == null || request.memberId() == null || request.pickupPointId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "会员和自提点不能为空");
        }
        // Take the current locking read before any ordinary SELECT. This is the snapshot boundary
        // that makes the following duplicate-leader check see a just-committed concurrent insert.
        PickupPoint point = pickupPoints.findByIdAndTenantIdForUpdate(request.pickupPointId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PICKUP_POINT_NOT_FOUND", "自提点不存在"));
        members.findByIdAndTenantId(request.memberId(), tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "MEMBER_NOT_FOUND", "会员不存在"));
        requireCommunity(tenantId, point.getCommunityId());
    }

    private Community requireCommunity(Long tenantId, Long id) {
        return communities.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COMMUNITY_NOT_FOUND", "社区不存在"));
    }

    private void apply(Community item, CommunityDtos.CommunityRequest request) {
        requireText(request.name(), "社区名称不能为空");
        requireText(request.address(), "社区地址不能为空");
        item.setName(trim(request.name(), 80));
        item.setAddress(trim(request.address(), 255));
        item.setContactName(trim(request.contactName(), 80));
        item.setContactPhone(trim(request.contactPhone(), 32));
        item.setEnabled(request.enabled() == null || request.enabled());
    }

    private void apply(PickupPoint item, CommunityDtos.PickupPointRequest request) {
        requireText(request.name(), "自提点名称不能为空");
        requireText(request.address(), "自提点地址不能为空");
        item.setCommunityId(request.communityId());
        item.setName(trim(request.name(), 80));
        item.setAddress(trim(request.address(), 255));
        item.setContactName(trim(request.contactName(), 80));
        item.setContactPhone(trim(request.contactPhone(), 32));
        item.setEnabled(request.enabled() == null || request.enabled());
    }

    private void apply(Leader item, CommunityDtos.LeaderRequest request) {
        int rate = request.commissionRateBps() == null ? 0 : request.commissionRateBps();
        if (rate < 0 || rate > 10000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "COMMISSION_RATE", "佣金比例需在 0-10000 基点之间");
        }
        item.setMemberId(request.memberId());
        item.setPickupPointId(request.pickupPointId());
        item.setCommunityId(pickupPoints.findByIdAndTenantId(request.pickupPointId(), item.getTenantId())
                .orElseThrow().getCommunityId());
        item.setCommissionRateBps(rate);
        String status = request.status() == null || request.status().isBlank() ? "ACTIVE" : request.status().toUpperCase();
        if (!java.util.Set.of("ACTIVE", "DISABLED").contains(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LEADER_STATUS", "团长状态无效");
        }
        item.setStatus(status);
    }

    private CommunityDtos.PickupPointView toView(PickupPoint item, Community community) {
        return new CommunityDtos.PickupPointView(item.getId(), item.getCommunityId(),
                community == null ? "" : community.getName(), item.getName(), item.getAddress(),
                item.getContactName(), item.getContactPhone(), item.getEnabled(), item.getCreatedAt());
    }

    private void requireText(String value, String message) {
        if (value == null || value.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", message);
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.substring(0, Math.min(max, trimmed.length()));
    }
}
