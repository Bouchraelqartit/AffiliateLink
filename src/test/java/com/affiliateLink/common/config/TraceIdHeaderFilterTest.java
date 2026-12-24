package com.affiliateLink.common.config;

import io.micrometer.tracing.CurrentTraceContext;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockFilterConfig;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TraceIdHeaderFilterTest {

    @Test
    void servletLifecycleUsesAnInfrastructureBeanThatModulithExcludesFromTracing() throws Exception {
        try (AnnotationConfigApplicationContext context = applicationContext(null)) {
            var definition = context.getBeanFactory().getBeanDefinition("traceIdHeaderFilter");
            TraceIdHeaderFilter filter = context.getBean(TraceIdHeaderFilter.class);
            assertThat(definition.getRole()).isEqualTo(BeanDefinition.ROLE_INFRASTRUCTURE);
            assertThat(AopUtils.isAopProxy(filter)).isFalse();

            filter.init(new MockFilterConfig("traceIdHeaderFilter"));
            MockHttpServletRequest request = new MockHttpServletRequest();
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();
            filter.doFilter(request, response, chain);

            assertThat(chain.getRequest()).isSameAs(request);
            assertThat(response.getHeader("X-Trace-Id")).isNull();
        }
    }

    @Test
    void responseContainsTheActiveTraceIdAndTheRequestContinues() throws Exception {
        Tracer tracer = mock(Tracer.class);
        CurrentTraceContext currentTrace = mock(CurrentTraceContext.class);
        TraceContext trace = mock(TraceContext.class);
        when(tracer.currentTraceContext()).thenReturn(currentTrace);
        when(currentTrace.context()).thenReturn(trace);
        when(trace.traceId()).thenReturn("11111111111111111111111111111111");

        try (AnnotationConfigApplicationContext context = applicationContext(tracer)) {
            TraceIdHeaderFilter filter = context.getBean(TraceIdHeaderFilter.class);
            filter.init(new MockFilterConfig("traceIdHeaderFilter"));
            MockHttpServletRequest request = new MockHttpServletRequest();
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertThat(response.getHeader("X-Trace-Id")).isEqualTo("11111111111111111111111111111111");
            assertThat(chain.getRequest()).isSameAs(request);
        }
    }

    @Test
    void missingActiveTraceStillAllowsTheRequestToContinue() throws Exception {
        Tracer tracer = mock(Tracer.class);
        CurrentTraceContext currentTrace = mock(CurrentTraceContext.class);
        when(tracer.currentTraceContext()).thenReturn(currentTrace);

        try (AnnotationConfigApplicationContext context = applicationContext(tracer)) {
            TraceIdHeaderFilter filter = context.getBean(TraceIdHeaderFilter.class);
            filter.init(new MockFilterConfig("traceIdHeaderFilter"));
            MockHttpServletRequest request = new MockHttpServletRequest();
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertThat(response.getHeader("X-Trace-Id")).isNull();
            assertThat(chain.getRequest()).isSameAs(request);
        }
    }

    private AnnotationConfigApplicationContext applicationContext(Tracer tracer) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        if (tracer != null) {
            context.registerBean("testTracer", Tracer.class, () -> tracer);
        }
        context.register(TraceIdHeaderFilter.class);
        context.refresh();
        return context;
    }
}
