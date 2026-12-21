package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.security.PostbackRateLimitException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = PostbackController.class)
public class PostbackRateLimitAdvice {

    private static final Logger log = LoggerFactory.getLogger(PostbackRateLimitAdvice.class);
    @ExceptionHandler(PostbackRateLimitException.class)
    public ResponseEntity<ProblemDetail> tooManyRequests(PostbackRateLimitException exception,
                                                        HttpServletRequest request) {
        log.atWarn()
                .addKeyValue("event", "postback")
                .addKeyValue("resultat", "refuse")
                .addKeyValue("raison", "LIMITE_POSTBACKS")
                .addKeyValue("retryAfterSeconds", exception.getRetryAfterSeconds())
                .log("Postback rate limited");

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.TOO_MANY_REQUESTS, exception.getMessage());
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(exception.getRetryAfterSeconds()))
                .body(problem);
    }
}
