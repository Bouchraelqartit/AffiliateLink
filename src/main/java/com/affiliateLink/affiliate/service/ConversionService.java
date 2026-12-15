package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.mapper.ConversionMapper;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.auth.api.CurrentUserApi;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import com.affiliateLink.common.BusinessConflictException;

@Service
public class ConversionService {

    private final CurrentUserApi currentUserApi;
    private final ConversionRegistrationService registrationService;
    private final ConversionRepository conversionRepository;
    private final ConversionMapper conversionMapper;

    public ConversionService(
            CurrentUserApi currentUserApi,
            ConversionRegistrationService registrationService,
            ConversionRepository conversionRepository,
            ConversionMapper conversionMapper
    ) {
        this.currentUserApi = currentUserApi;
        this.registrationService = registrationService;
        this.conversionRepository = conversionRepository;
        this.conversionMapper = conversionMapper;
    }

    public ConversionResult register(PostbackRequest request) {
        Long advertiserId =
                currentUserApi.requireAdvertiserProfileId();

        String orderId = request.orderId().strip();

        try {
            return registrationService.register(
                    advertiserId,
                    orderId,
                    request
            );
        } catch (DataIntegrityViolationException
                 | BusinessConflictException exception) {
            return conversionRepository
                    .findByAdvertiserIdAndOrderId(
                            advertiserId,
                            orderId
                    )
                    .map(existing -> new ConversionResult(
                            conversionMapper.toResponse(existing),
                            false
                    ))
                    .orElseThrow(() -> exception);
        }
    }
}