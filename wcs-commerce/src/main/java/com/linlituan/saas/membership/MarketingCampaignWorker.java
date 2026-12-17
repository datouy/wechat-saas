package com.linlituan.saas.membership;

import com.linlituan.saas.scheduling.ScheduledJobLocked;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MarketingCampaignWorker {
    private final MemberOperationsService operations;
    private final MarketingCampaignRepository campaigns;
    public MarketingCampaignWorker(MemberOperationsService operations, MarketingCampaignRepository campaigns) {
        this.operations = operations; this.campaigns = campaigns;
    }
    @Scheduled(fixedDelayString = "${app.marketing-campaign.poll-ms:3000}")
    @ScheduledJobLocked(key = "marketing-campaign", leaseSeconds = 180)
    public void process() {
        campaigns.findTop10ByStatusOrderByIdAsc("SENDING").forEach(campaign -> {
            for (int i = 0; i < 5 && operations.sendCampaignBatch(campaign.getTenantId(), campaign.getId()); i++) { }
        });
    }
}
