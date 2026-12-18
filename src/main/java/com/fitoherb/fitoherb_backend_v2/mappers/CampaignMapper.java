package com.fitoherb.fitoherb_backend_v2.mappers;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.CampaignReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.CampaignRes;
import com.fitoherb.fitoherb_backend_v2.entities.Campaign;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE, uses = ImageUrlBuilder.class)
public interface CampaignMapper {

    Campaign reqToEntity(CampaignReq req);

    @Mapping(target = "createdAt", dateFormat = "dd-MM-yyyy HH:mm:ss")
    @Mapping(target = "updatedAt", dateFormat = "dd-MM-yyyy HH:mm:ss")
    @Mapping(target = "imageUrl", source = "imagePath", qualifiedByName = "toCampaignPublicUrl")
    @Mapping(target = "imagePath", source = "imagePath", qualifiedByName = "toCampaignPublicUrl")
    CampaignRes entityToRes(Campaign campaign);

    void updateEntityFromReq(CampaignReq req, @MappingTarget Campaign campaign);
}
