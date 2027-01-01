package com.linlituan.saas.order;

import com.linlituan.saas.member.Member;
import com.linlituan.saas.member.MemberRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class OrderQueryService {
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final MemberRepository members;
    private final EntityManager entityManager;

    public OrderQueryService(OrderRepository orders, OrderItemRepository items,
                             MemberRepository members, EntityManager entityManager) {
        this.orders = orders;
        this.items = items;
        this.members = members;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public Page<Order> search(Long tenantId, Long storeId, String status, String deliveryType,
                              String keyword, int page, int size) {
        int safePage = Math.max(0, page - 1);
        int safeSize = Math.min(100, Math.max(1, size));
        String normalizedStatus = blank(status) ? null : status.trim().toUpperCase();
        String normalizedDelivery = blank(deliveryType) ? null : deliveryType.trim().toUpperCase();

        Set<Long> keywordOrderIds = null;
        if (!blank(keyword)) {
            String kw = keyword.trim();
            keywordOrderIds = new HashSet<>();
            // 1. Order number or pickup code (non-sensitive, indexed or short LIKE).
            if (kw.length() <= 40) {
                String pattern = "%" + kw + "%";
                for (Order o : orders.searchByOrderNoOrPickupCode(tenantId, pattern, PageRequest.of(0, 200))) {
                    keywordOrderIds.add(o.getId());
                }
            }
            // 2. Member nickname matches.
            List<Member> matchedMembers = members.findByTenantIdAndNicknameContainingIgnoreCaseOrderByCreatedAtDesc(
                    tenantId, kw, PageRequest.of(0, 100)).getContent();
            if (!matchedMembers.isEmpty()) {
                Set<Long> memberIds = matchedMembers.stream().map(Member::getId).collect(java.util.stream.Collectors.toSet());
                for (Order o : orders.findByTenantIdAndMemberIdInOrderByCreatedAtDesc(tenantId, memberIds,
                        PageRequest.of(0, 500))) {
                    keywordOrderIds.add(o.getId());
                }
            }
            // 3. Exact/substring phone match on decrypted receiver phone (never write plaintext phone into SQL).
            String digits = kw.replaceAll("\\D", "");
            if (digits.length() >= 7 && digits.length() == kw.length()) {
                for (Order o : recentCandidates(tenantId, storeId)) {
                    if (o.getReceiverPhone() != null && o.getReceiverPhone().contains(digits)) {
                        keywordOrderIds.add(o.getId());
                    }
                }
            }
            if (keywordOrderIds.isEmpty()) {
                return new PageImpl<>(List.of(), PageRequest.of(safePage, safeSize), 0);
            }
            if (keywordOrderIds.size() > 2000) {
                keywordOrderIds = keywordOrderIds.stream().limit(2000).collect(java.util.stream.Collectors.toSet());
            }
        }

        final Set<Long> idFilter = keywordOrderIds;
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Order> query = cb.createQuery(Order.class);
        Root<Order> root = query.from(Order.class);
        List<Predicate> predicates = basePredicates(cb, root, tenantId, storeId, normalizedStatus, normalizedDelivery);
        if (idFilter != null) predicates.add(root.get("id").in(idFilter));
        query.select(root).where(cb.and(predicates.toArray(new Predicate[0])))
                .orderBy(cb.desc(root.get("createdAt")));

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Order> countRoot = countQuery.from(Order.class);
        List<Predicate> countPredicates = basePredicates(cb, countRoot, tenantId, storeId, normalizedStatus, normalizedDelivery);
        if (idFilter != null) countPredicates.add(countRoot.get("id").in(idFilter));
        countQuery.select(cb.count(countRoot)).where(cb.and(countPredicates.toArray(new Predicate[0])));

        long total = entityManager.createQuery(countQuery).getSingleResult();
        List<Order> content = entityManager.createQuery(query)
                .setFirstResult(safePage * safeSize).setMaxResults(safeSize).getResultList();
        return new PageImpl<>(content, PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")), total);
    }

    private List<Order> recentCandidates(Long tenantId, Long storeId) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Order> query = cb.createQuery(Order.class);
        Root<Order> root = query.from(Order.class);
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(root.get("tenantId"), tenantId));
        if (storeId != null) predicates.add(cb.equal(root.get("storeId"), storeId));
        query.select(root).where(cb.and(predicates.toArray(new Predicate[0])))
                .orderBy(cb.desc(root.get("createdAt")));
        return entityManager.createQuery(query).setMaxResults(3000).getResultList();
    }

    private List<Predicate> basePredicates(CriteriaBuilder cb, Root<Order> root, Long tenantId, Long storeId,
                                           String status, String deliveryType) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(root.get("tenantId"), tenantId));
        if (storeId != null) predicates.add(cb.equal(root.get("storeId"), storeId));
        if (status != null) predicates.add(cb.equal(root.get("status"), status));
        if (deliveryType != null) predicates.add(cb.equal(root.get("deliveryType"), deliveryType));
        return predicates;
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
