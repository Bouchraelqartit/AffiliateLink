package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.mapper.ParticipationMapper;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ParticipationServiceTest {
    @Mock CurrentUserApi user; @Mock ProfileApi profile; @Mock CampaignApi campaigns;
    @Mock ParticipationRepository repository;
    private ParticipationService service(){return new ParticipationService(user,profile,campaigns,repository,Mappers.getMapper(ParticipationMapper.class),"https://affiliate.test");}
    private void publisher(){when(user.requirePublisherProfileId()).thenReturn(7L);}
    @Test void refusesPendingPublisherBeforeCampaignLookup(){publisher();when(profile.isProfileActive(7L)).thenReturn(false);assertThatThrownBy(() -> service().joinCampaign(4L)).isInstanceOf(BusinessConflictException.class);verifyNoInteractions(campaigns,repository);}
    @Test void refusesStoppedCampaign(){publisher();when(profile.isProfileActive(7L)).thenReturn(true);when(campaigns.getActivePayoutTermsForUpdate(4L)).thenThrow(new BusinessConflictException("paused"));assertThatThrownBy(() -> service().joinCampaign(4L)).isInstanceOf(BusinessConflictException.class);verifyNoInteractions(repository);}
    @Test void refusesDuplicateParticipation(){publisher();when(profile.isProfileActive(7L)).thenReturn(true);when(repository.existsByPublisherIdAndCampaignId(7L,4L)).thenReturn(true);assertThatThrownBy(() -> service().joinCampaign(4L)).isInstanceOf(BusinessConflictException.class);verify(repository,never()).saveAndFlush(any());}
    @Test void createsUniqueLinkFromAuthenticatedPublisher(){publisher();when(profile.isProfileActive(7L)).thenReturn(true);when(repository.saveAndFlush(any())).thenAnswer(i -> {Participation part=i.getArgument(0);ReflectionTestUtils.setField(part,"id",1L);return part;});var r=service().joinCampaign(4L);assertThat(r.publisherId()).isEqualTo(7L);assertThat(r.campaignId()).isEqualTo(4L);assertThat(r.affiliateLink()).isEqualTo("https://affiliate.test/r/"+r.code());assertThat(r.active()).isTrue();var order=inOrder(campaigns,repository);order.verify(campaigns).getActivePayoutTermsForUpdate(4L);order.verify(repository).existsByPublisherIdAndCampaignId(7L,4L);order.verify(repository).saveAndFlush(any());}
}
