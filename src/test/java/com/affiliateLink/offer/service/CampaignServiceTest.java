package com.affiliateLink.offer.service;

import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.dto.CreateCampaignRequest;
import com.affiliateLink.offer.entity.*;
import com.affiliateLink.offer.mapper.CampaignMapper;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OfferRepository;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.ApplicationEventPublisher;
import com.affiliateLink.offer.api.CampaignStopped;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CampaignServiceTest {

    @Mock CampaignRepository campaignRepository;
    @Mock OfferRepository offerRepository;
    @Mock CampaignMapper campaignMapper;
    @Mock ProfileApi profileApi;
    @Mock CurrentUserApi currentUser;
    @Mock ApplicationEventPublisher eventPublisher;
    @Mock Clock clock;

    @BeforeEach void eventClock() {
        lenient().when(clock.instant()).thenReturn(Instant.parse("2026-12-16T10:00:00Z"));
    }

    @InjectMocks CampaignService service;

    private Offer offer() {
        Offer offer = new Offer();
        offer.setAdvertiserId(10L);
        return offer;
    }

    private Campaign campaign() {
        Campaign campaign = new Campaign();
        campaign.setStartDate(LocalDate.now());
        campaign.setEndDate(LocalDate.now().plusDays(10));
        campaign.setOffer(offer());
        return campaign;
    }

    private CreateCampaignRequest request() {
        return new CreateCampaignRequest(
                "Campagne test",
                LocalDate.now(),
                LocalDate.now().plusDays(10),
                new BigDecimal("1000"),
                PayoutModel.CPC,
                new BigDecimal("5")
        );
    }

    @Test
    void shouldCreateCampaignForActiveAdvertiser() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Offer offer = offer();
        Campaign campaign = campaign();

        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        when(profileApi.isAdvertiserActive(10L)).thenReturn(true);
        when(campaignMapper.toEntity(any())).thenReturn(campaign);
        when(campaignRepository.save(campaign)).thenReturn(campaign);

        service.create(1L, request());

        assertThat(campaign.getOffer()).isSameAs(offer);
        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
        verify(campaignRepository).save(campaign);
    }

    @Test
    void shouldRejectCampaignForMissingOffer() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        when(offerRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(99L, request()))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(campaignRepository, never()).save(any());
    }

    @Test
    void shouldRejectCampaignForInactiveAdvertiser() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Offer offer = offer();
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer));
        when(profileApi.isAdvertiserActive(10L)).thenReturn(false);

        assertThatThrownBy(() -> service.create(1L, request()))
                .isInstanceOf(BusinessConflictException.class);

        verify(campaignRepository, never()).save(any());
    }

    @Test
    void shouldListAllCampaignsWhenStatusIsNull() {
        when(currentUser.isAdministrator()).thenReturn(true);
        Campaign campaign = campaign();
        when(campaignRepository.findAll()).thenReturn(List.of(campaign));

        service.findByStatus(null);

        verify(campaignRepository).findAll();
        verify(campaignRepository, never()).findByStatus(any());
    }

    @Test
    void shouldFilterCampaignsByStatus() {
        when(currentUser.isAdministrator()).thenReturn(true);
        when(campaignRepository.findByStatus(CampaignStatus.DRAFT))
                .thenReturn(List.of(campaign()));

        service.findByStatus(CampaignStatus.DRAFT);

        verify(campaignRepository).findByStatus(CampaignStatus.DRAFT);
    }

    @Test
    void shouldRejectStatusUpdateForMissingCampaign() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        when(campaignRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(99L, CampaignStatus.ACTIVE))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @ParameterizedTest
    @EnumSource(value = CampaignStatus.class,
            names = {"PAUSED", "ENDED"})
    void shouldRejectInvalidTransitionFromDraft(CampaignStatus requested) {
        when(profileApi.isAdvertiserActive(10L)).thenReturn(true);
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Campaign campaign = campaign();
        when(campaignRepository.findByIdForBudgetUpdate(1L)).thenReturn(Optional.of(campaign));

        assertThatThrownBy(() -> service.updateStatus(1L, requested))
                .isInstanceOf(InvalidStatusTransitionException.class);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.DRAFT);
    }

    @Test
    void shouldRejectReturnToDraft() {
        when(profileApi.isAdvertiserActive(10L)).thenReturn(true);
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        when(campaignRepository.findByIdForBudgetUpdate(1L))
                .thenReturn(Optional.of(campaign()));

        assertThatThrownBy(() -> service.updateStatus(1L, CampaignStatus.DRAFT))
                .isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void shouldPauseActiveCampaign() {
        when(profileApi.isAdvertiserActive(10L)).thenReturn(true);
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Campaign campaign = campaign();
        campaign.activate();

        when(campaignRepository.findByIdForBudgetUpdate(1L)).thenReturn(Optional.of(campaign));

        service.updateStatus(1L, CampaignStatus.PAUSED);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.PAUSED);
    }

    @Test
    void shouldEndActiveCampaign() {
        when(profileApi.isAdvertiserActive(10L)).thenReturn(true);
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Campaign campaign = campaign();
        campaign.activate();

        when(campaignRepository.findByIdForBudgetUpdate(1L)).thenReturn(Optional.of(campaign));

        service.updateStatus(1L, CampaignStatus.ENDED);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ENDED);
    }

    @Test
    void shouldEndPausedCampaign() {
        when(profileApi.isAdvertiserActive(10L)).thenReturn(true);
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Campaign campaign = campaign();
        campaign.activate();
        campaign.pause();

        when(campaignRepository.findByIdForBudgetUpdate(1L)).thenReturn(Optional.of(campaign));

        service.updateStatus(1L, CampaignStatus.ENDED);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ENDED);
    }

    @Test
    void shouldPauseCampaignsAfterAdvertiserSuspension() {
        Campaign first = campaign();
        Campaign second = campaign();
        first.activate();
        second.activate();

        when(campaignRepository.findAdvertiserCampaignsForUpdate(
                10L, CampaignStatus.ACTIVE))
                .thenReturn(List.of(first, second));

        service.pauseActiveCampaignsForAdvertiser(10L);

        assertThat(first.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        assertThat(second.getStatus()).isEqualTo(CampaignStatus.PAUSED);
    }

    @Test
    void shouldDoNothingWhenNoActiveCampaignsExist() {
        when(campaignRepository.findAdvertiserCampaignsForUpdate(
                10L, CampaignStatus.ACTIVE))
                .thenReturn(List.of());

        service.pauseActiveCampaignsForAdvertiser(10L);

        verify(campaignRepository).findAdvertiserCampaignsForUpdate(
                10L, CampaignStatus.ACTIVE);
    }

    @Test
    void shouldRejectCampaignCreationForAnotherAdvertisersOffer() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(20L);
        when(offerRepository.findById(1L)).thenReturn(Optional.of(offer()));

        assertThatThrownBy(() -> service.create(1L, request()))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(profileApi, campaignMapper);
        verify(campaignRepository, never()).save(any());
    }

    @Test
    void shouldRejectStatusChangeForAnotherAdvertisersCampaign() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(20L);
        Campaign campaign = campaign();
        campaign.activate();
        when(campaignRepository.findByIdForBudgetUpdate(1L)).thenReturn(Optional.of(campaign));

        assertThatThrownBy(() -> service.updateStatus(1L, CampaignStatus.PAUSED))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ACTIVE);
        verifyNoInteractions(profileApi);
    }

    @Test
    void shouldRejectStatusChangeWhenOwnerIsInactive() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        Campaign campaign = campaign();
        campaign.activate();
        when(campaignRepository.findByIdForBudgetUpdate(1L)).thenReturn(Optional.of(campaign));
        when(profileApi.isAdvertiserActive(10L)).thenReturn(false);

        assertThatThrownBy(() -> service.updateStatus(1L, CampaignStatus.PAUSED))
                .isInstanceOf(BusinessConflictException.class);

        assertThat(campaign.getStatus()).isEqualTo(CampaignStatus.ACTIVE);
    }

    @Test
    void shouldListOnlyCurrentAdvertisersCampaigns() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        when(campaignRepository.findByOffer_AdvertiserId(10L))
                .thenReturn(List.of(campaign()));

        service.findByStatus(null);

        verify(campaignRepository).findByOffer_AdvertiserId(10L);
        verify(campaignRepository, never()).findAll();
        verify(campaignRepository, never()).findByStatus(any());
    }

    @Test
    void shouldFilterCurrentAdvertisersCampaignsByStatus() {
        when(currentUser.requireAdvertiserProfileId()).thenReturn(10L);
        when(campaignRepository.findByOffer_AdvertiserIdAndStatus(
                10L, CampaignStatus.DRAFT)).thenReturn(List.of(campaign()));

        service.findByStatus(CampaignStatus.DRAFT);

        verify(campaignRepository).findByOffer_AdvertiserIdAndStatus(
                10L, CampaignStatus.DRAFT);
        verify(campaignRepository, never()).findAll();
        verify(campaignRepository, never()).findByStatus(any());
    }


    @Test
    void budgetExhaustionPausesCampaignAndPublishesPublicEvent() {
        Campaign c = campaign(); c.activate();
        ReflectionTestUtils.setField(c, "id", 4L);
        when(campaignRepository.findByIdForBudgetUpdate(4L)).thenReturn(Optional.of(c));
        service.pauseForExhaustedBudget(4L);
        assertThat(c.getStatus()).isEqualTo(CampaignStatus.PAUSED);
        verify(eventPublisher).publishEvent(argThat((Object e) -> e instanceof CampaignStopped stopped
                && stopped.campaignId().equals(4L) && stopped.status().equals("PAUSED")));
    }

    @Test
    void repeatedExhaustionDoesNotReviveAnEndedCampaign() {
        Campaign c = campaign(); c.activate(); c.end();
        ReflectionTestUtils.setField(c, "id", 4L);
        when(campaignRepository.findByIdForBudgetUpdate(4L)).thenReturn(Optional.of(c));
        service.pauseForExhaustedBudget(4L);
        assertThat(c.getStatus()).isEqualTo(CampaignStatus.ENDED);
    }
}
