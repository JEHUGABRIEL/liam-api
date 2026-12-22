package com.liamgroupe.backend.shared.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class WhatsAppLinkBuilder {

    private WhatsAppLinkBuilder() {
    }

    public static String buildLink(String phoneNumber, String message) {
        String phone = normalizePhoneNumber(phoneNumber);
        if (!phone.matches("[0-9]+")) {
            throw new IllegalArgumentException("Le numéro WhatsApp doit contenir des chiffres.");
        }
        String text = URLEncoder.encode(Objects.requireNonNull(message, "Le message est requis."),
                StandardCharsets.UTF_8).replace("+", "%20");
        return "https://wa.me/" + phone + "?text=" + text;
    }

    public static String normalizePhoneNumber(String phoneNumber) {
        return Objects.requireNonNull(phoneNumber, "Le numéro WhatsApp est requis.")
                .replaceAll("[\\p{Z}\\s+\\-]", "");
    }
}
