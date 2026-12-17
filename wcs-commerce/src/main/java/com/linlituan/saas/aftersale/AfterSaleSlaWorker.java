package com.linlituan.saas.aftersale;

import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
public class AfterSaleSlaWorker {
    private final AfterSaleRepository afterSales;

    public AfterSaleSlaWorker(AfterSaleRepository afterSales) {
        this.afterSales = afterSales;
    }

    @Scheduled(fixedDelayString = "${app.after-sale.poll-ms:60000}",
            initialDelayString = "${app.after-sale.initial-delay-ms:60000}")
    @ScheduledJobLocked(key = "after-sale-sla", leaseSeconds = 180)
    @Transactional
    public void markBreached() {
        List<AfterSale> rows = afterSales
                .findTop100BySlaBreachedFalseAndStatusInAndSlaDeadlineBeforeOrderBySlaDeadlineAsc(
                        List.of("PENDING", "WAIT_RETURN", "RETURNING", "WAIT_EXCHANGE"), Instant.now());
        rows.forEach(item -> item.setSlaBreached(true));
        afterSales.saveAll(rows);
    }
}
