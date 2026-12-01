package com.affiliateLink.profile.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

class AdvertiserCreateRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<ConstraintViolation<AdvertiserCreateRequest>> validate(String password) {
        return validator.validate(new AdvertiserCreateRequest(
                "acme@mail.com", password, "Acme", "Tech", "https://acme.com"));
    }

    @Test
    void aPasswordOfTenCharactersIsAccepted() {
        assertThat(validate("1234567890")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "   ", "123456789" })   // vide, blanc, 9 caractères
    void aBlankOrTooShortPasswordIsRefused(String password) {
        assertThat(validate(password))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("password");
    }

    @Test
    void aPasswordLongerThan72CharactersIsRefused() {
        assertThat(validate("a".repeat(73)))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("password");
    }
}