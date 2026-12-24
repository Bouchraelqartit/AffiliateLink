package com.affiliateLink.common.config;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;

@Configuration(proxyBeanMethods = false)
public class OpenTelemetryLoggingConfiguration {

    @Bean
    InitializingBean installOpenTelemetryLogbackAppender(ObjectProvider<OpenTelemetry> openTelemetry) {
        return () -> openTelemetry.ifAvailable(OpenTelemetryAppender::install);
    }

    @Bean
    ContextPropagatingTaskDecorator observabilityTaskDecorator() {
        return new ContextPropagatingTaskDecorator();
    }
}
