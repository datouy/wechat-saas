package com.linlituan.saas.wechat;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PaymentBillLineRepository extends JpaRepository<PaymentBillLine, Long> {
    List<PaymentBillLine> findByTenantIdAndBillDateOrderByOrderNoAsc(Long tenantId, LocalDate billDate);
    void deleteByTenantIdAndBillDate(Long tenantId, LocalDate billDate);
}
