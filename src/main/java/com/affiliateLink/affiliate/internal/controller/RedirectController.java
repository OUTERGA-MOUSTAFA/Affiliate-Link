package com.affiliateLink.affiliate.internal.controller;

import java.net.URI;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.affiliate.internal.service.ClickService;

import jakarta.servlet.http.HttpServletRequest;

/** Lien d'affiliation public : enregistre le clic puis redirige vers la page de l'offre. */
@RestController
@RequestMapping("/api")
public class RedirectController {

    private final ClickService clickService;

    public RedirectController(ClickService clickService) {
        this.clickService = clickService;
    }

    @GetMapping("/r/{code}")
    public ResponseEntity<Void> redirect(@PathVariable String code, HttpServletRequest request) {
        URI target = clickService.registerClick(code, request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(target)
                .cacheControl(CacheControl.noStore())   // chaque clic doit revenir au serveur
                .build();
    }
}