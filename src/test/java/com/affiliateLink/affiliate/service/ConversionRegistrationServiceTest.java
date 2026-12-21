package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.config.AffiliateProperties;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.entity.*;
import com.affiliateLink.affiliate.mapper.ConversionMapper;
import com.affiliateLink.affiliate.repository.*;
import com.affiliateLink.common.*;
import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.offer.api.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import static com.affiliateLink.affiliate.TestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConversionRegistrationServiceTest {
    @Mock ConversionRepository conversions; @Mock ClickRepository clicks; @Mock CampaignApi api;
    @Mock BudgetService budget; @Mock CommissionRepository commissions; @Mock ApplicationEventPublisher events;
    private ConversionRegistrationService service() {
        var properties = new AffiliateProperties(
                Duration.ofDays(30),
                Duration.ofMinutes(10),
                new AffiliateProperties.Postback(60)
        );
        return new ConversionRegistrationService(
            conversions, clicks, api, Mappers.getMapper(ConversionMapper.class),
            CLOCK, budget, commissions, events, properties
        );
    }
    private PostbackRequest request(Click c){return new PostbackRequest(c.getId(),"CMD-1001",ConversionType.SALE,null);}
    private void owned(Click c){when(clicks.findById(c.getId())).thenReturn(Optional.of(c));when(api.getConversionPolicy(4L)).thenReturn(new CampaignConversionPolicy(4L,15L,false,true));}
    private void save(){when(budget.reserveForConversion(4L,ConversionType.SALE,null)).thenReturn(new BudgetReservation(4L,new BigDecimal("50"),BigDecimal.ZERO,true));when(conversions.saveAndFlush(any())).thenAnswer(i -> {Conversion c=i.getArgument(0);ReflectionTestUtils.setField(c,"id",1L);return c;});}
    @Test void checksIdempotenceBeforeAgeOwnershipAndBudget(){Conversion old=conversion();when(conversions.findByAdvertiserIdAndOrderId(15L,"CMD-1001")).thenReturn(Optional.of(old));var r=service().register(15L,"CMD-1001",request(old.getClick()));assertThat(r.created()).isFalse();assertThat(r.response().id()).isEqualTo(1L);verifyNoInteractions(clicks,api,budget,commissions,events);}
    @Test void rejectsUnknownClick(){Click c=click(true);assertThatThrownBy(() -> service().register(15L,"CMD-1001",request(c))).isInstanceOf(ResourceNotFoundException.class);verifyNoInteractions(budget,commissions);}
    @Test void rejectsOtherAdvertisersClick(){Click c=click(true);when(clicks.findById(c.getId())).thenReturn(Optional.of(c));when(api.getConversionPolicy(4L)).thenReturn(new CampaignConversionPolicy(4L,99L,false,true));assertThatThrownBy(() -> service().register(15L,"CMD-1001",request(c))).isInstanceOf(AccessDeniedException.class);verifyNoInteractions(budget,commissions);}
    @Test void rejectsClickOlderThanThirtyDays(){Click c=click(true,NOW.minus(Duration.ofDays(30)).minusSeconds(1));owned(c);assertThatThrownBy(() -> service().register(15L,"CMD-1001",request(c))).isInstanceOf(BusinessConflictException.class);verifyNoInteractions(budget,commissions);}
    @Test void acceptsClickAtExactlyThirtyDays(){Click c=click(true,NOW.minus(Duration.ofDays(30)));owned(c);save();assertThat(service().register(15L,"CMD-1001",request(c)).created()).isTrue();}
    @Test void rejectsIncompatibleConversionType(){Click c=click(true);owned(c);PostbackRequest r=new PostbackRequest(c.getId(),"CMD-1001",ConversionType.SIGNUP,null);assertThatThrownBy(() -> service().register(15L,"CMD-1001",r)).isInstanceOf(BusinessConflictException.class);verifyNoInteractions(budget,commissions);}
    @Test void budgetFailureSavesNeitherConversionNorCommission(){Click c=click(true);owned(c);when(budget.reserveForConversion(4L,ConversionType.SALE,null)).thenThrow(new BusinessConflictException("budget"));assertThatThrownBy(() -> service().register(15L,"CMD-1001",request(c))).isInstanceOf(BusinessConflictException.class);verify(conversions,never()).saveAndFlush(any());verifyNoInteractions(commissions,events);}
    @Test void registersConversionAndCommissionBeforePublishingExhaustion(){Click c=click(true);owned(c);save();var r=service().register(15L,"CMD-1001",request(c));assertThat(r.created()).isTrue();assertThat(r.response().clickId()).isEqualTo(c.getId());var order=inOrder(budget,conversions,commissions,events);order.verify(budget).reserveForConversion(4L,ConversionType.SALE,null);order.verify(conversions).saveAndFlush(any());order.verify(commissions).saveAndFlush(argThat(cm -> cm.getStatus()==CommissionStatus.EN_ATTENTE && cm.getConversion()!=null));order.verify(events).publishEvent(isA(BudgetEpuise.class));}
}
