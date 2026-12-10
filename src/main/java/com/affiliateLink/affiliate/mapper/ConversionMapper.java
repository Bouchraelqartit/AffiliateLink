package com.affiliateLink.affiliate.mapper;

import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.entity.Conversion;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface ConversionMapper {

    @Mapping(target = "clickId", source = "click.id")
    ConversionResponse toResponse(Conversion conversion);
}