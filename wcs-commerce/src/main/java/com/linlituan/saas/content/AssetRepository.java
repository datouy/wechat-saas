package com.linlituan.saas.content;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AssetRepository extends JpaRepository<Asset, Long> {
    List<Asset> findTop200ByTenantIdOrderByCreatedAtDesc(Long tenantId);
    List<Asset> findTop200ByTenantIdAndMemberIdIsNullOrderByCreatedAtDesc(Long tenantId);
    Optional<Asset> findByIdAndTenantId(Long id, Long tenantId);
    Optional<Asset> findByTenantIdAndAssetKey(Long tenantId, String assetKey);

    @Query("select coalesce(sum(a.sizeBytes), 0) from Asset a where a.tenantId = :tenantId")
    long sumSizeBytesByTenantId(@Param("tenantId") Long tenantId);
}
