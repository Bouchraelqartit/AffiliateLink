package com.affiliateLink.affiliate.dto;

import com.affiliateLink.affiliate.entity.ConversionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record PostbackRequest(

        @NotNull
        UUID clickId,

        @NotBlank
        @Size(max = 100)
        String orderId,

        @NotNull
        ConversionType type,

        @DecimalMin("0.01")
        @Digits(integer = 17, fraction = 2)
        BigDecimal saleAmount

) {
}