package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.ContestantRegistrationRequest;
import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.PageantEdition;
import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import com.liamgroupe.backend.pageant.repository.ContestantRegistrationRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.security.CurrentUserProvider;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.REJECTED;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.SUBMITTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContestantRegistrationServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2025, 6, 30);
    private static final LocalDate ELIGIBLE_BIRTHDAY = TODAY.minusYears(18);
    private static final String PHONE = "+236 75 12-34 56";
    private static final String DIGITS = "23675123456";
    private static final URI SUPABASE_URL = URI.create("https://example.supabase.co");

    @Mock
    private PageantEditionService editions;
    @Mock
    private ContestantRegistrationRepository registrations;
    @Mock
    private CurrentUserProvider currentUser;

    private ContestantRegistrationService service;

    @BeforeEach
    void setUp() {
        service = new ContestantRegistrationService(editions, registrations, currentUser, SUPABASE_URL, 18,
                Clock.fixed(Instant.parse("2025-06-29T23:30:00Z"), ZoneOffset.UTC));
    }

    @Test
    void acceptsAnAnonymousCandidateOnHerBirthdayAndTheDeadlineInBangui() {
        openEditionWithDeadline(TODAY);
        saveRegistration();
        var result = service.register(request("   ", PHONE, ELIGIBLE_BIRTHDAY, null));

        assertThat(result.registrationId()).isEqualTo(17L);
        assertThat(result.status()).isEqualTo(SUBMITTED);
        var saved = captureRegistration();
        assertThat(saved.getUserId()).isNull();
        assertThat(saved.getEmail()).isNull();
        assertThat(saved.getPhone()).isEqualTo(DIGITS);
    }

    @Test
    void keepsTheAuthenticatedUserAndStoresThePhotoUrlUnchanged() {
        openEditionWithDeadline(null);
        var userId = UUID.randomUUID();
        var url = SUPABASE_URL + "/storage/v1/object/public/pageant-photos/portrait%20candidate.webp";
        when(currentUser.getCurrentUserId()).thenReturn(Optional.of(userId));
        saveRegistration();

        assertThat(service.register(request(" Candidate@Example.Test ", PHONE, ELIGIBLE_BIRTHDAY, url)).status())
                .isEqualTo(SUBMITTED);
        verify(registrations).existsByEditionIdAndEmail(1L, "candidate@example.test");
        var saved = captureRegistration();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getEmail()).isEqualTo("candidate@example.test");
        assertThat(saved.getPhotoUrl()).isEqualTo(url);
    }

    @Test
    void refusesAnEntryWithoutAnOpenEdition() {
        when(editions.getCurrentOpenEditionForRegistration())
                .thenThrow(new BusinessRuleException("Les inscriptions sont fermées"));

        assertThatThrownBy(() -> service.register(request(null, PHONE, ELIGIBLE_BIRTHDAY, null)))
                .isInstanceOf(BusinessRuleException.class).hasMessage("Les inscriptions sont fermées");
        verifyNoInteractions(registrations, currentUser);
    }

    @Test
    void refusesAnEntryAfterTheDeadlineInBangui() {
        openEditionWithDeadline(TODAY.minusDays(1));

        assertThatThrownBy(() -> service.register(request(null, PHONE, ELIGIBLE_BIRTHDAY, null)))
                .isInstanceOf(BusinessRuleException.class).hasMessage("La date limite d'inscription est dépassée");
    }

    @Test
    void refusesAnEntryOneDayBeforeTheMinimumAge() {
        openEditionWithDeadline(null);

        assertThatThrownBy(() -> service.register(request(null, PHONE, ELIGIBLE_BIRTHDAY.plusDays(1), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("18 ans");
    }

    @Test
    void refusesABirthDateInTheFuture() {
        openEditionWithDeadline(null);

        assertThatThrownBy(() -> service.register(request(null, PHONE, TODAY.plusDays(1), null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("dans le passé");
    }

    @Test
    void refusesAnEntryWithoutEitherContact() {
        openEditionWithDeadline(null);

        assertThatThrownBy(() -> service.register(request(" ", " ", ELIGIBLE_BIRTHDAY, null)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("téléphone");
    }

    @Test
    void refusesAnAlreadyRegisteredPhoneEvenWithOtherFormatting() {
        openEditionWithDeadline(null);
        when(registrations.existsByEditionIdAndPhone(1L, DIGITS)).thenReturn(true);

        assertThatThrownBy(() -> service.register(request(null, PHONE, ELIGIBLE_BIRTHDAY, null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("numéro de téléphone");
    }

    @Test
    void refusesAnAlreadyRegisteredEmailWithDifferentCapitalization() {
        openEditionWithDeadline(null);
        when(registrations.existsByEditionIdAndEmail(1L, "candidate@example.test")).thenReturn(true);

        assertThatThrownBy(() -> service.register(request("Candidate@Example.Test", PHONE, ELIGIBLE_BIRTHDAY, null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("cet email");
    }

    @ParameterizedTest
    @CsvSource({
            "idx_contestant_registration_unique_phone_per_edition, numéro de téléphone",
            "idx_contestant_registration_unique_email_per_edition, cet email"
    })
    void convertsKnownConcurrentUniqueViolations(String index, String message) {
        openEditionWithDeadline(null);
        var violation = new ConstraintViolationException("duplicate", new SQLException("duplicate", "23505"), index);
        when(registrations.saveAndFlush(any(ContestantRegistration.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate", violation));

        assertThatThrownBy(() -> service.register(request("candidate@example.test", PHONE, ELIGIBLE_BIRTHDAY, null)))
                .isInstanceOf(ConflictException.class).hasMessageContaining(message);
    }

    @Test
    void refusesAPhotoOutsideTheConfiguredPublicBucket() {
        openEditionWithDeadline(null);
        String url = SUPABASE_URL + "/storage/v1/object/public/pageant-photos/%2e%2e/shop-images/photo.webp";

        assertThatThrownBy(() -> service.register(request(null, PHONE, ELIGIBLE_BIRTHDAY, url)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("pageant-photos");
    }

    @ParameterizedTest
    @CsvSource({
            "SUBMITTED, SUBMITTED, false", "SUBMITTED, REVIEWING, true",
            "SUBMITTED, APPROVED, false", "SUBMITTED, REJECTED, true",
            "REVIEWING, SUBMITTED, false", "REVIEWING, REVIEWING, false",
            "REVIEWING, APPROVED, true", "REVIEWING, REJECTED, true",
            "APPROVED, SUBMITTED, false", "APPROVED, REVIEWING, false",
            "APPROVED, APPROVED, false", "APPROVED, REJECTED, false",
            "REJECTED, SUBMITTED, false", "REJECTED, REVIEWING, false",
            "REJECTED, APPROVED, false", "REJECTED, REJECTED, false"
    })
    void enforcesEveryStatusTransition(RegistrationStatus from, RegistrationStatus to, boolean allowed) {
        var edition = new PageantEdition(2025, "Miss Centrafrique 2025", null);
        ReflectionTestUtils.setField(edition, "id", 1L);
        var registration = new ContestantRegistration(edition, null, "Candidate de test", null, DIGITS,
                ELIGIBLE_BIRTHDAY, "Bangui", null, null);
        registration.setStatus(from);
        String originalReason = from == REJECTED ? "Premier motif de refus" : null;
        registration.setRejectionReason(originalReason);
        ReflectionTestUtils.setField(registration, "createdAt", LocalDateTime.of(2025, 1, 1, 0, 0));
        when(registrations.findByIdForUpdate(17L)).thenReturn(Optional.of(registration));
        String reason = to == REJECTED ? "  Informations manquantes  " : null;

        if (allowed) {
            var response = service.updateStatus(17L, to, reason);
            assertThat(response.status()).isEqualTo(to);
            assertThat(response.rejectionReason()).isEqualTo(reason == null ? null : reason.strip());
            verify(registrations).flush();
        } else {
            assertThatThrownBy(() -> service.updateStatus(17L, to, reason))
                    .isInstanceOf(BusinessRuleException.class).hasMessageContaining(from.name())
                    .hasMessageContaining(to.name());
            assertThat(registration.getStatus()).isEqualTo(from);
            assertThat(registration.getRejectionReason()).isEqualTo(originalReason);
            verify(registrations, never()).flush();
        }
    }

    private void openEditionWithDeadline(LocalDate deadline) {
        var edition = new PageantEdition(2025, "Miss Centrafrique 2025", deadline);
        edition.setRegistrationOpen(true);
        ReflectionTestUtils.setField(edition, "id", 1L);
        when(editions.getCurrentOpenEditionForRegistration()).thenReturn(edition);
    }

    private void saveRegistration() {
        when(registrations.saveAndFlush(any(ContestantRegistration.class))).thenAnswer(invocation -> {
            ContestantRegistration saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 17L);
            return saved;
        });
    }

    private ContestantRegistration captureRegistration() {
        var registration = ArgumentCaptor.forClass(ContestantRegistration.class);
        verify(registrations).saveAndFlush(registration.capture());
        return registration.getValue();
    }

    private static ContestantRegistrationRequest request(String email, String phone, LocalDate birthDate, String photoUrl) {
        return new ContestantRegistrationRequest("Candidate de test", email, phone, birthDate, "Bangui", null, photoUrl);
    }
}
