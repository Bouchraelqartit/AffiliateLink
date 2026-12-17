package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.mapper.ConversionMapper;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.BusinessConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.Optional;
import static com.affiliateLink.affiliate.TestFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConversionServiceTest {
    @Mock CurrentUserApi user;@Mock ConversionRegistrationService registration;@Mock ConversionRepository repository;
    private ConversionService service(){return new ConversionService(user,registration,repository,Mappers.getMapper(ConversionMapper.class));}
    @Test void concurrentDuplicateReturnsExistingConversion(){var c=conversion();var r=new PostbackRequest(c.getClick().getId()," CMD-1001 ",ConversionType.SALE,null);when(user.requireAdvertiserProfileId()).thenReturn(15L);when(registration.register(15L,"CMD-1001",r)).thenThrow(new DataIntegrityViolationException("unique"));when(repository.findByAdvertiserIdAndOrderId(15L,"CMD-1001")).thenReturn(Optional.of(c));assertThat(service().register(r).created()).isFalse();}
    @Test void realBudgetConflictIsNotTurnedIntoSuccess(){var r=new PostbackRequest(click(true).getId(),"CMD-1001",ConversionType.SALE,null);when(user.requireAdvertiserProfileId()).thenReturn(15L);when(registration.register(15L,"CMD-1001",r)).thenThrow(new BusinessConflictException("budget"));assertThatThrownBy(() -> service().register(r)).isInstanceOf(BusinessConflictException.class).hasMessage("budget");}
}
