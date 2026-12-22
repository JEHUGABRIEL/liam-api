package com.liamgroupe.backend.shared.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsAppNumberConfigurationTest {

    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(WhatsAppNumberConfiguration.class);

    @Test
    void rejectsTheSameNumberEvenWhenFormattedDifferently() {
        context.withPropertyValues("liam.whatsapp.shop.number=+236 76 00 00 00",
                        "liam.whatsapp.restaurant.number=236-76000000")
                .run(startup -> {
                    assertThat(startup).hasFailed();
                    assertThat(startup.getStartupFailure())
                            .hasRootCauseMessage("Les numéros WhatsApp de la boutique et du restaurant doivent être distincts.");
                });
    }

    @Test
    void acceptsTwoDistinctNumbers() {
        context.withPropertyValues("liam.whatsapp.shop.number=+236 70 00 00 00",
                        "liam.whatsapp.restaurant.number=+236 76 00 00 00")
                .run(startup -> assertThat(startup).hasSingleBean(WhatsAppNumberConfiguration.class));
    }

    @Test
    void startsWhenOnlyOneNumberIsConfigured() {
        context.withPropertyValues("liam.whatsapp.restaurant.number=+236 76 00 00 00")
                .run(startup -> assertThat(startup).hasSingleBean(WhatsAppNumberConfiguration.class));
    }
}
