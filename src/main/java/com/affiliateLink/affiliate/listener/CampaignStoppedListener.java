package com.affiliateLink.affiliate.listener;

import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.offer.api.CampaignStopped;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
public class CampaignStoppedListener {
    private final ParticipationRepository participations;

    public CampaignStoppedListener(ParticipationRepository participations) {
        this.participations = participations;
    }

    @ApplicationModuleListener
    public void on(CampaignStopped event) {
        participations.deactivateByCampaignId(event.campaignId());
    }
}
