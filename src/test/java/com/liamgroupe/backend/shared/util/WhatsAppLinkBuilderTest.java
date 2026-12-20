package com.liamgroupe.backend.shared.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class WhatsAppLinkBuilderTest {

    @Test
    void cleansTheNumberAndEncodesTheMessageInUtf8() {
        assertThat(WhatsAppLinkBuilder.buildLink("+236 75-00\u00a000 00", "Été ☀️ & café + 50% ?"))
                .isEqualTo("https://wa.me/23675000000?text=%C3%89t%C3%A9%20%E2%98%80%EF%B8%8F"
                        + "%20%26%20caf%C3%A9%20%2B%2050%25%20%3F");
    }

    @Test
    void refusesAValueThatCannotBeAWhatsAppNumber() {
        assertThatIllegalArgumentException().isThrownBy(() -> WhatsAppLinkBuilder.buildLink("236/other", "Bonjour"));
    }
}
