package com.fitoherb.fitoherb_backend_v2.controllers;

import com.fitoherb.fitoherb_backend_v2.dtos.requests.CampaignReq;
import com.fitoherb.fitoherb_backend_v2.dtos.requests.CampaignStatusReq;
import com.fitoherb.fitoherb_backend_v2.dtos.responses.CampaignRes;
import com.fitoherb.fitoherb_backend_v2.services.CampaignService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/campaigns")
@Tag(name = "Campaigns", description = "Management of supplier sales campaigns.")
public class CampaignController {

    private final CampaignService campaignService;

    @Operation(summary = "List campaigns", description = "Lists campaigns ordered by startDate DESC. Sellers receive active campaigns; admins and managers receive all.")
    @PreAuthorize("@authorizationService.isAdminOrSeller()")
    @GetMapping
    public ResponseEntity<List<CampaignRes>> listCampaigns(@RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok(campaignService.listCampaigns(active));
    }

    @Operation(summary = "Create campaign", description = "Creates a new supplier campaign with optional image upload.")
    @PreAuthorize("@authorizationService.isAdminOrManager()")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CampaignRes> createCampaign(
            @RequestPart("data") @Valid CampaignReq data,
            @RequestPart(value = "image", required = false) MultipartFile image
    ) {
        CampaignRes created = campaignService.createCampaign(data, image);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Update campaign", description = "Updates an existing campaign and optionally replaces its image.")
    @PreAuthorize("@authorizationService.isAdminOrManager()")
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CampaignRes> updateCampaign(
            @PathVariable String id,
            @RequestPart("data") @Valid CampaignReq data,
            @RequestPart(value = "image", required = false) MultipartFile image
    ) {
        return ResponseEntity.ok(campaignService.updateCampaign(id, data, image));
    }

    @Operation(summary = "Update campaign status", description = "Activates or deactivates a campaign.")
    @PreAuthorize("@authorizationService.isAdminOrManager()")
    @PatchMapping("/{id}/status")
    public ResponseEntity<CampaignRes> updateStatus(
            @PathVariable String id,
            @RequestBody @Valid CampaignStatusReq req
    ) {
        return ResponseEntity.ok(campaignService.updateStatus(id, req.getActive()));
    }

    @Operation(summary = "Delete campaign", description = "Deletes a campaign and its associated image from storage.")
    @PreAuthorize("@authorizationService.isAdminOrManager()")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteCampaign(@PathVariable String id) {
        campaignService.deleteCampaign(id);
        return ResponseEntity.noContent().build();
    }
}
