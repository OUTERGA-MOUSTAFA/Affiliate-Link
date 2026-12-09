package com.affiliateLink.affiliate.internal.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.affiliate.internal.dto.ConversionResponse;
import com.affiliateLink.affiliate.internal.dto.PostbackRequest;
import com.affiliateLink.affiliate.internal.service.PostbackResult;
import com.affiliateLink.affiliate.internal.service.PostbackService;
import com.affiliateLink.profile.CurrentProfile;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class PostbackController {

    private final PostbackService postbackService;

    public PostbackController(PostbackService postbackService) {
        this.postbackService = postbackService;
    }

    /**
     * La marque déclare une inscription ou une vente sur un clic.
     * 201 à la création, 200 si la même commande a déjà été déclarée (rien n'est créé).
     * L'advertiser vient du token, jamais du corps.
     */
    @PostMapping("/postbacks")
    @PreAuthorize("hasRole('ADVERTISER')")
    public ResponseEntity<ConversionResponse> declare(@Valid @RequestBody PostbackRequest request,
            @AuthenticationPrincipal CurrentProfile current) {
        PostbackResult result = postbackService.declare(current.id(), request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(ConversionResponse.from(result.conversion()));
    }
}