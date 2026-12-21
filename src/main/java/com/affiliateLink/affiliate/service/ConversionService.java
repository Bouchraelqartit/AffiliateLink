package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.affiliate.mapper.ConversionMapper;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.auth.api.CurrentUserApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import com.affiliateLink.common.BusinessConflictException;

@Service
public class ConversionService {

    private static final Logger log = LoggerFactory.getLogger(ConversionService.class);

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
        try {
            Long advertiserId = currentUserApi.requireAdvertiserProfileId();
            ConversionResult result = registerOrFindDuplicate(advertiserId, request);
            log.atInfo()
                    .addKeyValue("event", "postback")
                    .addKeyValue("resultat", result.created() ? "accepte" : "doublon")
                    .addKeyValue("raison", "AUCUNE")
                    .log("Postback processed");

            if (result.created()) {
                log.atInfo()
                        .addKeyValue("event", "commission_created")
                        .addKeyValue("modele", request.type() == ConversionType.SIGNUP ? "CPL" : "CPA")
                        .log("Commission created");
            }
            return result;
        } catch (RuntimeException failure) {
            logFailure(failure);
            throw failure;
        }
    }

    private ConversionResult registerOrFindDuplicate(Long advertiserId, PostbackRequest request) {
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

    private void logFailure(RuntimeException failure) {
        String reason = refusalReason(failure);
        if (reason != null) {
            log.atInfo()
                    .addKeyValue("event", "postback")
                    .addKeyValue("resultat", "refuse")
                    .addKeyValue("raison", reason)
                    .log("Postback refused");
            return;
        }

        log.atError()
                .addKeyValue("event", "postback_failure")
                .addKeyValue("errorType", failure.getClass().getSimpleName())
                .log("Postback processing failed");
    }

    private String refusalReason(RuntimeException failure) {
        if (failure instanceof PostbackRejection.Explained explained) {
            return explained.reason().name();
        }
        if (failure instanceof AccessDeniedException) {
            return "ACCES_REFUSE";
        }
        if (failure instanceof ResourceNotFoundException) {
            return "RESSOURCE_INTROUVABLE";
        }
        if (failure instanceof DataIntegrityViolationException) {
            return "CONTRAINTE_PERSISTENCE";
        }
        if (failure instanceof BusinessConflictException) {
            return "CONFLIT_METIER";
        }
        if (failure instanceof IllegalArgumentException) {
            return "PARAMETRES_INVALIDES";
        }
        return null;
    }
}
