package com.affiliateLink.profile.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.affiliateLink.offer.internal.entity.Niche;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

class PublisherCreateRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Set<ConstraintViolation<PublisherCreateRequest>> validate(String password) {
        return validator.validate(new PublisherCreateRequest(
                "sara@mail.com", password, "Sara", "Alami", Niche.TECH, "bio", "MA"));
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

    @Test
    void toStringNeverShowsThePasswordNorTheEmail() {
        PublisherCreateRequest request = new PublisherCreateRequest(
                "sara@mail.com", "Password123!", "Sara", "Alami", Niche.TECH, "bio", "MA");

        assertThat(request.toString())
                .doesNotContain("Password123!")
                .doesNotContain("sara@mail.com");
    }
}
