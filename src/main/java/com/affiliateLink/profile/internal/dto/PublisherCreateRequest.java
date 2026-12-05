package com.affiliateLink.profile.internal.dto;

import com.affiliateLink.offer.internal.entity.Niche;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PublisherCreateRequest(@NotBlank @Email String email,
                @NotBlank @Size(min = 10, max = 72) String password,
                @NotBlank String firstName,
                @NotBlank String lastName,
                @NotNull Niche niche,
                String bio,
                @NotBlank String country) {
        @Override
        public String toString() {
                return "PublisherCreateRequest[email=***, password=***, country=" + country + "]";
        }
}
