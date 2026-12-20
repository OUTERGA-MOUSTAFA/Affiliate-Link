package com.affiliateLink.affiliate.internal.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.affiliateLink.affiliate.internal.dto.ParticipationResponse;
import com.affiliateLink.affiliate.internal.entity.Participation;
import com.affiliateLink.affiliate.internal.service.ParticipationService;
import com.affiliateLink.profile.CurrentProfile;

@RestController
@RequestMapping("/api")
public class ParticipationController {

    private final ParticipationService participationService;

    public ParticipationController(ParticipationService participationService) {
        this.participationService = participationService;
    }

    /** Le publisher vient du token, jamais du corps ni de l'URL. */
    @PostMapping("/campaigns/{campaignId}/participations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('PUBLISHER')")
    public ParticipationResponse join(@PathVariable Long campaignId,
            @AuthenticationPrincipal CurrentProfile current) {
        Participation participation = participationService.join(campaignId, current.id());
        return ParticipationResponse.from(participation, linkFor(participation.getCode()));
    }

    /** Lien public de redirection : http(s)://hôte/r/{code} (route servie en US2). */
    private static String linkFor(String code) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/r/{code}")
                .buildAndExpand(code)
                .toUriString();
    }
}