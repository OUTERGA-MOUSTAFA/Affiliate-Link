package com.affiliateLink.offer.internal.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.offer.internal.dto.CampaignCreateRequest;
import com.affiliateLink.offer.internal.dto.CampaignResponse;
import com.affiliateLink.offer.internal.dto.CampaignStatusUpdateRequest;
import com.affiliateLink.offer.internal.entity.CampaignStatus;
import com.affiliateLink.offer.internal.service.CampaignService;
import com.affiliateLink.profile.CurrentProfile;
import com.affiliateLink.profile.Role;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class CampaignController {

    private final CampaignService campaignService;

    public CampaignController(CampaignService campaignService) {
        this.campaignService = campaignService;
    }

     /** Un advertiser ne voit que ses campagnes ; admin et publisher voient tout. */
    private static Long advertiserFilterFor(CurrentProfile current) {
        return current.role() == Role.ADVERTISER ? current.id() : null;
    }
    @PostMapping("/offres/{offerId}/campaigns")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADVERTISER') and @offerSecurity.isOfferOwner(#offerId, principal)")
    public CampaignResponse create(@PathVariable Long offerId,
            @Valid @RequestBody CampaignCreateRequest request) {// @Valid katsbe9 @PreAuthorize
                //DispatcherServlet → lire JSON + @Valid → proxy de @PreAuthorize → mon méthode
        return campaignService.create(offerId, request);
    }
    
    @PatchMapping("/campaigns/{id}/status")
     @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN') or @offerSecurity.isCampaignOwner(#id, principal)")// hasAnyRole kat3ni 1 men bezaf roles
    public void updateStatus(@PathVariable Long id,
            @Valid @RequestBody CampaignStatusUpdateRequest request) {
            ///DispatcherServlet → lire JSON + @Valid → proxy de @PreAuthorize → mon méthode
        campaignService.changeStatus(id, request.status());
    }

     @GetMapping("/campaigns")
    @PreAuthorize("isAuthenticated()")
    public List<CampaignResponse> findAll(@RequestParam(required = false) CampaignStatus status,
            @AuthenticationPrincipal CurrentProfile current) {
        return campaignService.findAll(status, advertiserFilterFor(current));
    }

}