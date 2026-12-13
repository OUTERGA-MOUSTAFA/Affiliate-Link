package com.affiliateLink.common;

import java.util.List;

import org.springframework.data.domain.Page;

// Page sérialisée en JSON avec un contrat stable (Spring Data déconseille de renvoyer PageImpl tel quel).
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}