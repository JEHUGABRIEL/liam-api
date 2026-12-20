package com.liamgroupe.backend.shared.util;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class OrderNumberGeneratorTest {

    private final OrderNumberGenerator generator =
            new OrderNumberGenerator(Clock.fixed(Instant.parse("2026-01-15T23:59:59Z"), ZoneOffset.UTC));

    @Test
    void generatesOneThousandCandidatesWithTheExpectedPrefixDateAndSuffix() {
        for (int attempt = 0; attempt < 1000; attempt++) {
            assertThat(generator.generate("ord")).matches("ORD-20260115-[0-9]{4}");
        }
    }

    @Test
    void refusesInvalidPrefixes() {
        assertThatIllegalArgumentException().isThrownBy(() -> generator.generate("ORD/OTHER"));
    }
}
