package com.linlituan.saas.appointment;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AppointmentServiceRepository extends JpaRepository<AppointmentServiceEntity, Long> {
    List<AppointmentServiceEntity> findByTenantIdOrderByCreatedAtDesc(Long tenantId);
    Optional<AppointmentServiceEntity> findByIdAndTenantId(Long id, Long tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AppointmentServiceEntity s where s.id = :id and s.tenantId = :tenantId")
    Optional<AppointmentServiceEntity> findByIdAndTenantIdForUpdate(@Param("id") Long id,
                                                                    @Param("tenantId") Long tenantId);
}

