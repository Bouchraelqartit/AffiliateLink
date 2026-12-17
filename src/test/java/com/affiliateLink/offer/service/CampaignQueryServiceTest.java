package com.affiliateLink.offer.service;

import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.offer.entity.*;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignQueryServiceTest {
    @Mock CampaignRepository repository;@Mock ProfileApi profiles;
    private CampaignQueryService service(){return new CampaignQueryService(repository,profiles);}
    private Campaign campaign(){Offer o=new Offer();o.setAdvertiserId(15L);o.setLandingUrl("https://example.test");Campaign c=new Campaign();c.setOffer(o);c.setName("Test");c.setEndDate(LocalDate.now().plusDays(1));c.setBudget(new BigDecimal("1000"));c.setPayoutValue(new BigDecimal("50"));c.setPayoutModel(PayoutModel.CPA_FIXED);ReflectionTestUtils.setField(c,"id",4L);return c;}
    @Test void cannotSpendOnPausedCampaignButHistoricalTermsStayReadable(){Campaign c=campaign();when(repository.findByIdForBudgetUpdate(4L)).thenReturn(Optional.of(c));assertThatThrownBy(() -> service().getActivePayoutTermsForUpdate(4L)).isInstanceOf(BusinessConflictException.class);assertThat(service().getPayoutTermsForUpdate(4L).budget()).isEqualByComparingTo("1000");verifyNoInteractions(profiles);}
    @Test void advertiserSuspensionStopsSpendingBeforeAsyncCampaignPause(){Campaign c=campaign();c.activate();when(repository.findByIdForBudgetUpdate(4L)).thenReturn(Optional.of(c));when(profiles.isAdvertiserActive(15L)).thenReturn(false);assertThatThrownBy(() -> service().getActivePayoutTermsForUpdate(4L)).isInstanceOf(BusinessConflictException.class);}
    @Test void activeOwnerAndCampaignExposePayoutAndTrackingTarget(){Campaign c=campaign();c.activate();when(repository.findByIdForBudgetUpdate(4L)).thenReturn(Optional.of(c));when(repository.findById(4L)).thenReturn(Optional.of(c));when(profiles.isAdvertiserActive(15L)).thenReturn(true);assertThat(service().getActivePayoutTermsForUpdate(4L).campaignId()).isEqualTo(4L);assertThat(service().getTrackingTarget(4L).active()).isTrue();assertThat(service().getCampaignSummary(4L).name()).isEqualTo("Test");}
}
