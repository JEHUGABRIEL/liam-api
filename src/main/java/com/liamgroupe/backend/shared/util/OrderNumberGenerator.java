package com.liamgroupe.backend.shared.util;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

@Component
public final class OrderNumberGenerator {

    private final Clock clock;

    public OrderNumberGenerator() {
        this(Clock.systemUTC());
    }

    OrderNumberGenerator(Clock clock) {
        this.clock = clock;
    }

    public String generate(String prefix) {
        if (prefix == null || !prefix.matches("[A-Za-z0-9]+")) {
            throw new IllegalArgumentException("Le préfixe doit contenir des lettres ou des chiffres.");
        }
        String date = LocalDate.now(clock).format(DateTimeFormatter.BASIC_ISO_DATE);
        int suffix = ThreadLocalRandom.current().nextInt(10_000);
        return String.format(Locale.ROOT, "%s-%s-%04d", prefix.toUpperCase(Locale.ROOT), date, suffix);
    }
}
