package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.PageantEdition;
import com.liamgroupe.backend.pageant.repository.ContestantRegistrationRepository;
import com.liamgroupe.backend.pageant.repository.PageantEditionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.REJECTED;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.SUBMITTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "SHOP_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = {
        "supabase.url=https://example.supabase.co",
        "supabase.jwks-url=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "supabase.service-role-key=storage-test-key"
})
@Transactional
class PageantPersistenceIntegrationTest {

    @Autowired
    private PageantEditionRepository editions;

    @Autowired
    private ContestantRegistrationRepository registrations;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("DB_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_MIGRATION_URL", () -> System.getenv("SHOP_TEST_DB_URL"));
        properties.add("DB_USERNAME", () -> System.getenv("SHOP_TEST_DB_USERNAME"));
        properties.add("DB_PASSWORD", () -> System.getenv("SHOP_TEST_DB_PASSWORD"));
    }

    @Test
    void findsOpenEditionAndGuestRegistrationsScopedToIt() {
        var first = editions.save(new PageantEdition(2026, "Miss Centrafrique 2026", null));
        var second = editions.save(new PageantEdition(2027, "Miss Centrafrique 2027", null));
        first.setRegistrationOpen(true);
        assertThat(editions.findByYear(2026)).contains(first);
        assertThat(editions.existsByRegistrationOpenTrue()).isTrue();
        assertThat(editions.findFirstByRegistrationOpenTrue()).contains(first);

        var guest = registrations.save(registration(first, null, "+23670000001"));
        registrations.save(registration(first, null, "+23670000002"));
        registrations.save(registration(second, "candidate@example.test", "+23670000001"));
        registrations.save(registration(first, "candidate@example.test", "+23670000003"));

        assertThat(guest.getUserId()).isNull();
        assertThat(guest.getStatus()).isEqualTo(SUBMITTED);
        assertThat(registrations.existsByEditionIdAndPhone(first.getId(), "+23670000001")).isTrue();
        assertThat(registrations.existsByEditionIdAndEmail(first.getId(), "candidate@example.test")).isTrue();
        assertThat(registrations.findByEditionIdAndStatus(first.getId(), SUBMITTED, PageRequest.of(0, 1))
                .getTotalElements()).isEqualTo(3);
        assertThat(registrations.findByEditionId(second.getId(), PageRequest.of(0, 1))
                .getTotalElements()).isEqualTo(1);
        assertThat(registrations.findByStatus(REJECTED, PageRequest.of(0, 1))).isEmpty();
        assertThat(registrations.findByEditionIdAndStatusOrderByCreatedAtAsc(first.getId(), SUBMITTED))
                .extracting(ContestantRegistration::getCreatedAt).isSorted();
    }

    @Test
    void rejectsDuplicatePhoneInSameEdition() {
        var edition = editions.save(new PageantEdition(2026, "Miss Centrafrique 2026", null));
        registrations.saveAndFlush(registration(edition, null, "+23670000001"));

        assertThatThrownBy(() -> registrations.saveAndFlush(registration(edition, null, "+23670000001")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("idx_contestant_registration_unique_phone_per_edition");
    }

    @Test
    void rejectsDuplicateEmailInSameEditionEvenWithDifferentPhones() {
        var edition = editions.save(new PageantEdition(2026, "Miss Centrafrique 2026", null));
        registrations.saveAndFlush(registration(edition, "candidate@example.test", "+23670000001"));

        assertThatThrownBy(() -> registrations.saveAndFlush(
                registration(edition, "candidate@example.test", "+23670000002")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("idx_contestant_registration_unique_email_per_edition");
    }

    @Test
    void requiresAReasonWhenRejected() {
        var edition = editions.save(new PageantEdition(2026, "Miss Centrafrique 2026", null));
        var rejectedWithReason = registration(edition, null, "+23670000001");
        rejectedWithReason.setStatus(REJECTED);
        rejectedWithReason.setRejectionReason("Dossier incomplet");
        registrations.saveAndFlush(rejectedWithReason);

        var rejectedWithoutReason = registration(edition, null, "+23670000002");
        rejectedWithoutReason.setStatus(REJECTED);
        assertThatThrownBy(() -> registrations.saveAndFlush(rejectedWithoutReason))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("chk_contestant_registration_rejected_reason");
    }

    private ContestantRegistration registration(PageantEdition edition, String email, String phone) {
        return new ContestantRegistration(edition, null, "Candidate de test", email, phone,
                LocalDate.of(2000, 2, 2), "Bangui", null, null);
    }
}
