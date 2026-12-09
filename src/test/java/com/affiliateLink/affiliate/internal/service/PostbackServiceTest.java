package com.affiliateLink.affiliate.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.hibernate.exception.ConstraintViolationException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import com.affiliateLink.affiliate.internal.dto.PostbackRequest;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.ConversionType;
import com.affiliateLink.affiliate.internal.repository.ConversionRepository;
import com.affiliateLink.affiliate.internal.service.impliments.PostbackServiceImpl;
import com.affiliateLink.common.ConflictException;

@ExtendWith(MockitoExtension.class)
class PostbackServiceTest {

    private static final long SALMA = 20L;
    private static final UUID CLICK_ID = UUID.fromString("3f1c9a2e-7b4d-4c1a-9e2f-5d6a7b8c9d0e");
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final Instant INSTANT = Instant.parse("2026-12-09T12:00:00Z");
    private static final PostbackRequest CMD_1001 = new PostbackRequest(CLICK_ID, "CMD-1001", ConversionType.SALE);

    @Mock
    ConversionRepository conversionRepository;

    private PostbackServiceImpl postbackService;

    @BeforeEach
    void setUp() {
        postbackService = new PostbackServiceImpl(conversionRepository, Clock.fixed(INSTANT, ZONE));
    }

    @Test
    void aNewDeclarationCreatesAConversion() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-1001")).thenReturn(Optional.empty());
        when(conversionRepository.saveAndFlush(any(Conversion.class))).thenAnswer(invocation -> {
            Conversion conversion = invocation.getArgument(0);
            ReflectionTestUtils.setField(conversion, "id", 1L);
            return conversion;
        });

        PostbackResult result = postbackService.declare(SALMA, CMD_1001);

        ArgumentCaptor<Conversion> saved = ArgumentCaptor.forClass(Conversion.class);
        verify(conversionRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getAdvertiserId()).isEqualTo(SALMA);
        assertThat(saved.getValue().getClickId()).isEqualTo(CLICK_ID);
        assertThat(saved.getValue().getOrderId()).isEqualTo("CMD-1001");
        assertThat(saved.getValue().getType()).isEqualTo(ConversionType.SALE);
        assertThat(saved.getValue().getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(INSTANT, ZONE));
        assertThat(result.created()).isTrue();
        assertThat(result.conversion().getId()).isEqualTo(1L);
    }

        @Test
    void aDeclarationSentAgainCreatesNothingAndReturnsTheSameConversion() {
        Conversion existing = new Conversion(CLICK_ID, SALMA, "CMD-1001", ConversionType.SALE, LocalDateTime.now());
        ReflectionTestUtils.setField(existing, "id", 1L);
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-1001")).thenReturn(Optional.of(existing));

        PostbackResult result = postbackService.declare(SALMA, CMD_1001);

        assertThat(result.created()).isFalse();
        assertThat(result.conversion()).isSameAs(existing);
        verify(conversionRepository, never()).saveAndFlush(any());
    }

    @Test
    void twoSimultaneousIdenticalDeclarationsEndInAConflictForTheSecond() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-1001")).thenReturn(Optional.empty());
        when(conversionRepository.saveAndFlush(any(Conversion.class)))
                .thenThrow(integrityViolation("uk_affiliate_conversions_advertiser_order"));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void anotherIntegrityErrorIsNotHidden() {
        when(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-1001")).thenReturn(Optional.empty());
        when(conversionRepository.saveAndFlush(any(Conversion.class)))
                .thenThrow(integrityViolation("fk_affiliate_conversions_click"));

        assertThatThrownBy(() -> postbackService.declare(SALMA, CMD_1001))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /**
     * Comme Spring : DataIntegrityViolationException qui enveloppe l'exception
     * Hibernate et le nom de la contrainte.
     */
    private static DataIntegrityViolationException integrityViolation(String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("could not execute statement", null, constraint));
    }
}