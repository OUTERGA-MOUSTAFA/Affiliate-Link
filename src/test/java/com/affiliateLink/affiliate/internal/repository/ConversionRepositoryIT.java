package com.affiliateLink.affiliate.internal.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.affiliateLink.PostgresTestConfiguration;
import com.affiliateLink.affiliate.internal.entity.Click;
import com.affiliateLink.affiliate.internal.entity.Conversion;
import com.affiliateLink.affiliate.internal.entity.ConversionType;
import com.affiliateLink.affiliate.internal.entity.Participation;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class ConversionRepositoryIT {

    private static final long SALMA = 20L;
    private static final long KARIM = 21L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 12, 0);

    @Autowired ParticipationRepository participationRepository;
    @Autowired ClickRepository clickRepository;
    @Autowired ConversionRepository conversionRepository;

    private UUID clickId;

    @BeforeEach
    void givenAClick() {
        Long participationId = participationRepository.save(new Participation(7L, 12L, "aB3dE5gH7j")).getId();
        clickId = clickRepository.saveAndFlush(new Click(participationId, "a".repeat(64), true, NOW)).getId();
    }

    @Test
    void aSavedConversionIsFoundByItsAdvertiserAndOrderNumber() {
        Long id = conversionRepository.saveAndFlush(
                new Conversion(clickId, SALMA, "CMD-1001", ConversionType.SALE, NOW)).getId();

        assertThat(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-1001"))
                .hasValueSatisfying(found -> assertThat(found.getId()).isEqualTo(id));
    }

    @Test
    void theSameOrderNumberFromAnotherBrandIsNotTheSameDeclaration() {
        conversionRepository.saveAndFlush(new Conversion(clickId, SALMA, "CMD-1001", ConversionType.SALE, NOW));

        assertThat(conversionRepository.findByAdvertiserIdAndOrderId(KARIM, "CMD-1001")).isEmpty();
    }

    @Test
    void anUnknownOrderNumberIsNotFound() {
        assertThat(conversionRepository.findByAdvertiserIdAndOrderId(SALMA, "CMD-9999")).isEmpty();
    }
}