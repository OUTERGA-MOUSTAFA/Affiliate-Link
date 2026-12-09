package com.affiliateLink.affiliate.internal.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import com.affiliateLink.affiliate.internal.entity.ConversionType;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;

class PostbackRequestTest {

    private static final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private static final UUID CLICK_ID = UUID.fromString("3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e");

    @Test
    void aCompleteDeclarationIsValid() {
        assertThat(violations(new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE))).isEmpty();
    }

    @Test
    void theClickIdIsRequired() {
        assertThat(invalidFields(new PostbackRequest(null, "CMD-1001", ConversionType.SALE)))
                .containsExactly("clickId");
    }

    @Test
    void theOrderIdIsRequiredAndNotBlank() {
        assertThat(invalidFields(new PostbackRequest(CLICK_ID, null, ConversionType.SALE))).containsExactly("orderId");
        assertThat(invalidFields(new PostbackRequest(CLICK_ID, "   ", ConversionType.SALE))).containsExactly("orderId");
    }

    @Test
    void theOrderIdFitsInTheColumn() {
        assertThat(violations(new PostbackRequest(CLICK_ID, "C".repeat(100), ConversionType.SALE))).isEmpty();
        assertThat(invalidFields(new PostbackRequest(CLICK_ID, "C".repeat(101), ConversionType.SALE)))
                .containsExactly("orderId");
    }

    @Test
    void theTypeIsRequired() {
        assertThat(invalidFields(new PostbackRequest(CLICK_ID, "CMD-1001", null))).containsExactly("type");
    }

    @Test
    void surroundingSpacesAreRemovedSoTheSameOrderIsNotDeclaredTwice() {
                PostbackRequest request = new PostbackRequest(CLICK_ID, "  CMD-1001\t", ConversionType.SALE);

        assertThat(request.orderId()).isEqualTo("CMD-1001");
    }

    // ---------- helpers ----------

    private Set<ConstraintViolation<PostbackRequest>> violations(PostbackRequest request) {
        return validator.validate(request);
    }

    private Set<String> invalidFields(PostbackRequest request) {
        return violations(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }
}