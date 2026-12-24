package com.affiliateLink.affiliate.config;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.service.ConversionResult;
import com.affiliateLink.affiliate.service.ConversionService;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PostbackObservationAspectTest {

    private final ObservationRegistry observations = ObservationRegistry.create();
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final RecordingHandler recording = new RecordingHandler();
    private final ConversionService target = mock(ConversionService.class);
    private final PostbackRequest request = new PostbackRequest(
            UUID.fromString("11111111-1111-4111-8111-111111111111"),
            "US3-observation", ConversionType.SALE, null);
    private ConversionService observedService;

    @BeforeEach
    void configureProxy() {
        observations.observationConfig()
                .observationHandler(new DefaultMeterObservationHandler(meters))
                .observationHandler(recording);
        AspectJProxyFactory proxy = new AspectJProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAspect(new PostbackObservationAspect(observations));
        observedService = proxy.getProxy();
    }

    @Test
    void normalServiceCallCreatesAnObservationWithoutAnIdentifierInMetricTags() {
        ConversionResult expected = new ConversionResult(null, true);
        when(target.register(request)).thenAnswer(invocation -> {
            assertThat(observations.getCurrentObservation()).isNotNull();
            return expected;
        });

        assertThat(observedService.register(request)).isSameAs(expected);

        assertThat(recording.started).isEqualTo(1);
        assertThat(recording.stopped).isEqualTo(1);
        assertThat(recording.context.getName()).isEqualTo("affiliate.postback.processing");
        assertThat(recording.context.getHighCardinalityKeyValue("clickId").getValue())
                .isEqualTo(request.clickId().toString());
        assertThat(meters.getMeters()).isNotEmpty().allSatisfy(meter ->
                assertThat(meter.getId().getTag("clickId")).isNull());
        assertThat(meters.get("affiliate.postback.processing").timer().count()).isEqualTo(1);
        assertThat(observations.getCurrentObservation()).isNull();
    }

    @Test
    void failureIsPropagatedAndTheObservationAndScopeAreClosed() {
        IllegalStateException failure = new IllegalStateException("Business processing failed");
        when(target.register(request)).thenThrow(failure);

        assertThatThrownBy(() -> observedService.register(request)).isSameAs(failure);

        assertThat(recording.context.getError()).isSameAs(failure);
        assertThat(recording.stopped).isEqualTo(1);
        assertThat(observations.getCurrentObservation()).isNull();
    }

    @Test
    void postbackObservationKeepsTheExistingRequestAsItsParent() {
        Observation parent = Observation.start("http.server.requests", observations);
        try (Observation.Scope scope = parent.openScope()) {
            observedService.register(request);
            assertThat(recording.context.getParentObservation()).isSameAs(parent);
            assertThat(observations.getCurrentObservation()).isSameAs(parent);
        } finally {
            parent.stop();
        }
    }

    private static class RecordingHandler implements ObservationHandler<Observation.Context> {

        private Observation.Context context;
        private int started;
        private int stopped;

        @Override
        public boolean supportsContext(Observation.Context candidate) {
            return "affiliate.postback.processing".equals(candidate.getName());
        }

        @Override
        public void onStart(Observation.Context candidate) {
            context = candidate;
            started++;
        }

        @Override
        public void onStop(Observation.Context candidate) {
            stopped++;
        }
    }
}
