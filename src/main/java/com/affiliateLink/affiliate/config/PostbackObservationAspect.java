package com.affiliateLink.affiliate.config;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Aspect
@Component
@ConditionalOnProperty(name = "app.observability.enabled", havingValue = "true", matchIfMissing = true)
public class PostbackObservationAspect {

    private final ObservationRegistry observationRegistry;

    public PostbackObservationAspect(ObservationRegistry observationRegistry) {
        this.observationRegistry = observationRegistry;
    }

    @Around(
            value = "execution(* com.affiliateLink.affiliate.service.ConversionService.register(..)) && args(request)",
            argNames = "invocation,request"
    )
    public Object observePostback(ProceedingJoinPoint invocation, PostbackRequest request) throws Throwable {
        Observation observation = Observation.createNotStarted("affiliate.postback.processing", observationRegistry)
                .contextualName("affiliate postback");

        if (request != null && request.clickId() != null) {
            observation.highCardinalityKeyValue("clickId", request.clickId().toString());
        }

        observation.start();
        try (Observation.Scope scope = observation.openScope()) {
            return invocation.proceed();
        } catch (Throwable failure) {
            observation.error(failure);
            throw failure;
        } finally {
            observation.stop();
        }
    }
}
