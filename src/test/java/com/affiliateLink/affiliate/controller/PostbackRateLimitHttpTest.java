package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.TestFixtures.MutableClock;
import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.security.*;
import com.affiliateLink.affiliate.service.*;
import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.time.Duration;
import java.util.UUID;
import static com.affiliateLink.affiliate.TestFixtures.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PostbackRateLimitHttpTest {
    ConversionService conversions;
    CurrentUserApi user;
    MutableClock clock;
    MockMvc mvc;
    String body="{\"clickId\":\"11111111-1111-4111-8111-111111111111\",\"orderId\":\"CMD-1001\",\"type\":\"SALE\"}";
    @BeforeEach void setUp(){
        conversions=mock(ConversionService.class);user=mock(CurrentUserApi.class);clock=new MutableClock();
        when(user.requireAdvertiserProfileId()).thenReturn(15L);
        when(conversions.register(any())).thenReturn(new ConversionResult(new ConversionResponse(1L,UUID.randomUUID(),15L,"CMD-1001",ConversionType.SALE,NOW),false));
        mvc=MockMvcBuilders.standaloneSetup(new PostbackController(conversions))
                .addInterceptors(new PostbackRateLimitInterceptor(user,new PostbackRateLimiter(clock,5)))
                .setControllerAdvice(new GlobalExceptionHandler(),new PostbackRateLimitAdvice()).build();
    }
    private void firstFive() throws Exception {for(int i=0;i<5;i++)mvc.perform(post("/api/v1/postbacks").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());}
    @Test void sixthRequestIs429BeforeBodyValidationOrBusinessProcessing() throws Exception {
        firstFive();mvc.perform(post("/api/v1/postbacks").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isTooManyRequests()).andExpect(header().string("Retry-After","60"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429)).andExpect(jsonPath("$.instance").value("/api/v1/postbacks"));
        verify(conversions,times(5)).register(any());
    }
    @Test void otherAdvertiserIsNotBlocked() throws Exception {firstFive();when(user.requireAdvertiserProfileId()).thenReturn(99L);mvc.perform(post("/api/v1/postbacks").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());verify(conversions,times(6)).register(any());}
    @Test void nextMinuteAllowsRetryWithoutSleeping() throws Exception {firstFive();clock.advance(Duration.ofMinutes(1));mvc.perform(post("/api/v1/postbacks").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());}
}
