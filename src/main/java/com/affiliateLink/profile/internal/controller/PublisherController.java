package com.affiliateLink.profile.internal.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.affiliateLink.profile.internal.dto.PublisherCreateRequest;
import com.affiliateLink.profile.internal.dto.PublisherResponse;
import com.affiliateLink.profile.internal.service.PublisherService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class PublisherController {

    private final PublisherService publisherService;

    public PublisherController(PublisherService publisherService) {
        this.publisherService = publisherService;
    }

     @PostMapping("/publishers")
    @ResponseStatus(HttpStatus.CREATED)
    public PublisherResponse create(@Valid @RequestBody PublisherCreateRequest request) {
        return PublisherResponse.from(publisherService.create(request));
    }

    @GetMapping("/publishers")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PublisherResponse> findAll() {
        return publisherService.findAll().stream()
                .map(PublisherResponse::from)
                .toList();
    }

    @GetMapping("/publishers/{id}")
    @PreAuthorize("hasRole('ADMIN') or #id == principal.id()")
    public PublisherResponse findById(@PathVariable Long id) {
        return PublisherResponse.from(publisherService.findById(id));
    }
   
}
