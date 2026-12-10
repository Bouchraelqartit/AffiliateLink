package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ConversionResponse;

public record ConversionResult(
        ConversionResponse response,
        boolean created
) {
}