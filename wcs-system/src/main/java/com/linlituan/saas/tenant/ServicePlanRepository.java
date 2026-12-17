package com.linlituan.saas.tenant;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServicePlanRepository extends JpaRepository<ServicePlan, Long> {
    Optional<ServicePlan> findByCode(String code);
    List<ServicePlan> findByActiveTrueOrderByPriceCentAscCodeAsc();
}
