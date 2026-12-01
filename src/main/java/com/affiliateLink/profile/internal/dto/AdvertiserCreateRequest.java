package com.affiliateLink.profile.internal.dto;

import org.hibernate.validator.constraints.Length;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AdvertiserCreateRequest(
                @NotBlank @Email String email,
                @NotBlank @Size(min = 10, max = 72) String password, // hit ByCrypt ka yakhed ghir 72 lewlini o idir
                                                                     // bihem comparision
                @NotBlank @NotNull @Length(max = 60) String nomEntreprise,
                @NotBlank @NotNull @Length(max = 40) String secteur,
                @Length(max = 100) String siteWeb) {
        @Override
        public String toString() {
                return "AdvertiserCreateRequest[email=***, password=***, nomEntreprise=" + nomEntreprise + "]";
        }
}
