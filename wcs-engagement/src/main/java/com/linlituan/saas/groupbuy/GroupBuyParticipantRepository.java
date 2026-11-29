package com.linlituan.saas.groupbuy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface GroupBuyParticipantRepository extends JpaRepository<GroupBuyParticipant, Long> {
    List<GroupBuyParticipant> findByGroupBuyIdOrderByJoinedAtAsc(Long groupBuyId);
    long countByGroupBuyId(Long groupBuyId);
    boolean existsByGroupBuyIdAndMemberId(Long groupBuyId, Long memberId);
    java.util.Optional<GroupBuyParticipant> findByGroupBuyIdAndMemberId(Long groupBuyId, Long memberId);
    long countByGroupBuyIdIn(java.util.List<Long> groupBuyIds);

    @Query("select p.groupBuyId as groupBuyId, count(p) as total from GroupBuyParticipant p " +
            "where p.groupBuyId in :ids group by p.groupBuyId")
    List<GroupBuyCount> countGrouped(@Param("ids") java.util.List<Long> ids);

    interface GroupBuyCount {
        Long getGroupBuyId();
        Long getTotal();
    }
}

