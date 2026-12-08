package com.affiliateLink.affiliate.mapper;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.entity.Participation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface ParticipationMapper {

    @Mapping(target = "affiliateLink", source = "affiliateLink")
    ParticipationResponse toResponse(
            Participation participation,
            String affiliateLink
    );
}