package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.ContestantPublicResponse;
import com.liamgroupe.backend.pageant.dto.ContestantRegistrationAdminResponse;
import com.liamgroupe.backend.pageant.dto.ContestantRegistrationRequest;
import com.liamgroupe.backend.pageant.dto.ContestantRegistrationResponse;
import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import com.liamgroupe.backend.pageant.repository.ContestantRegistrationRepository;
import com.liamgroupe.backend.shared.config.SupabaseLocalTest;
import com.liamgroupe.backend.shared.config.SupabaseProperties;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.security.CurrentUserProvider;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.APPROVED;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.REJECTED;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.REVIEWING;
import static com.liamgroupe.backend.pageant.entity.RegistrationStatus.SUBMITTED;

@Service
public class ContestantRegistrationService {

    private static final ZoneId BANGUI = ZoneId.of("Africa/Bangui");
    private static final String PHOTO_BUCKET_PATH = "/storage/v1/object/public/pageant-photos/";
    private static final String INVALID_PHOTO = "L’URL de la photo doit désigner un fichier du bucket pageant-photos.";
    private static final String PHONE_CONFLICT = "Une inscription existe déjà pour ce numéro de téléphone";
    private static final String EMAIL_CONFLICT = "Une inscription existe déjà pour cet email";
    private static final Map<RegistrationStatus, Set<RegistrationStatus>> STATUS_TRANSITIONS = Map.of(
            SUBMITTED, Set.of(REVIEWING, REJECTED),
            REVIEWING, Set.of(APPROVED, REJECTED),
            APPROVED, Set.of(),
            REJECTED, Set.of()
    );

    private final PageantEditionService editions;
    private final ContestantRegistrationRepository registrations;
    private final CurrentUserProvider currentUser;
    private final URI supabaseUrl;
    private final boolean localSupabase;
    private final String photoBucketPath;
    private final int minAge;
    private final Clock clock;

    @Autowired
    public ContestantRegistrationService(PageantEditionService editions,
            ContestantRegistrationRepository registrations, CurrentUserProvider currentUser,
            SupabaseProperties supabase, @Value("${liam.pageant.min-age}") int minAge, Environment environment,
            @Value("${liam.neon.storage-url:}") String neonStorageUrl) {
        this(editions, registrations, currentUser, environment.acceptsProfiles(Profiles.of("neon-poc & !prod"))
                        ? URI.create(neonStorageUrl) : supabase.url(), minAge, Clock.systemUTC(),
                SupabaseLocalTest.allowsHttp(environment, supabase.url()),
                environment.acceptsProfiles(Profiles.of("neon-poc & !prod")) ? "/pageant-photos/" : PHOTO_BUCKET_PATH);
    }

    ContestantRegistrationService(PageantEditionService editions, ContestantRegistrationRepository registrations,
            CurrentUserProvider currentUser, URI supabaseUrl, int minAge, Clock clock) {
        this(editions, registrations, currentUser, supabaseUrl, minAge, clock, false, PHOTO_BUCKET_PATH);
    }

    private ContestantRegistrationService(PageantEditionService editions, ContestantRegistrationRepository registrations,
            CurrentUserProvider currentUser, URI supabaseUrl, int minAge, Clock clock, boolean localSupabase, String photoBucketPath) {
        this.editions = editions;
        this.registrations = registrations;
        this.currentUser = currentUser;
        this.supabaseUrl = supabaseUrl;
        this.localSupabase = localSupabase;
        this.photoBucketPath = photoBucketPath;
        this.minAge = minAge;
        this.clock = clock;
    }

    @Transactional
    public ContestantRegistrationResponse register(ContestantRegistrationRequest request) {
        var edition = editions.getCurrentOpenEditionForRegistration();
        LocalDate today = LocalDate.ofInstant(clock.instant(), BANGUI);
        if (edition.getRegistrationDeadline() != null && today.isAfter(edition.getRegistrationDeadline())) {
            throw new BusinessRuleException("La date limite d'inscription est dépassée");
        }
        validateAge(request.birthDate(), today);
        validatePhotoUrl(request.photoUrl());
        String phone = normalizePhone(request.phone());
        var email = request.email();
        if (registrations.existsByEditionIdAndPhone(edition.getId(), phone)) {
            throw new ConflictException(PHONE_CONFLICT);
        }
        if (email != null && registrations.existsByEditionIdAndEmail(edition.getId(), email)) {
            throw new ConflictException(EMAIL_CONFLICT);
        }

        var registration = new ContestantRegistration(edition, currentUser.getCurrentUserId().orElse(null),
                request.fullName(), email, phone, request.birthDate(), request.city(), request.motivation(),
                request.photoUrl());
        try {
            var saved = registrations.saveAndFlush(registration);
            return new ContestantRegistrationResponse(saved.getId(), saved.getStatus());
        } catch (DataIntegrityViolationException error) {
            if (error.getCause() instanceof ConstraintViolationException constraint
                    && "23505".equals(constraint.getSQLState())) {
                if ("idx_contestant_registration_unique_phone_per_edition".equals(constraint.getConstraintName())) {
                    throw new ConflictException(PHONE_CONFLICT);
                }
                if ("idx_contestant_registration_unique_email_per_edition".equals(constraint.getConstraintName())) {
                    throw new ConflictException(EMAIL_CONFLICT);
                }
            }
            throw error;
        }
    }

    @Transactional(readOnly = true)
    public List<ContestantPublicResponse> getApprovedContestantsForCurrentEdition() {
        Long editionId = editions.getCurrentOpenEdition().id();
        return registrations.findByEditionIdAndStatusOrderByCreatedAtAsc(editionId, APPROVED).stream()
                .map(registration -> new ContestantPublicResponse(registration.getFullName(), registration.getCity(),
                        registration.getPhotoUrl(), registration.getMotivation()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ContestantRegistrationAdminResponse> listRegistrations(Long editionId, RegistrationStatus status,
            Pageable pageable) {
        Page<ContestantRegistration> result;
        if (editionId != null && status != null) {
            result = registrations.findByEditionIdAndStatus(editionId, status, pageable);
        } else if (editionId != null) {
            result = registrations.findByEditionId(editionId, pageable);
        } else if (status != null) {
            result = registrations.findByStatus(status, pageable);
        } else {
            result = registrations.findAll(pageable);
        }
        return result.map(ContestantRegistrationService::toAdminResponse);
    }

    @Transactional(readOnly = true)
    public ContestantRegistrationAdminResponse getRegistration(Long id) {
        return registrations.findById(id).map(ContestantRegistrationService::toAdminResponse)
                .orElseThrow(ContestantRegistrationService::registrationNotFound);
    }

    @Transactional
    public ContestantRegistrationAdminResponse updateStatus(Long registrationId, RegistrationStatus newStatus,
            String rejectionReason) {
        String reason = validateRejectionReason(newStatus, rejectionReason);
        var registration = registrations.findByIdForUpdate(registrationId)
                .orElseThrow(ContestantRegistrationService::registrationNotFound);
        RegistrationStatus currentStatus = registration.getStatus();
        if (!STATUS_TRANSITIONS.get(currentStatus).contains(newStatus)) {
            throw new BusinessRuleException(
                    "La transition de %s vers %s n’est pas autorisée.".formatted(currentStatus, newStatus));
        }

        registration.setStatus(newStatus);
        registration.setRejectionReason(reason);
        registrations.flush();
        return toAdminResponse(registration);
    }

    private static String validateRejectionReason(RegistrationStatus newStatus, String rejectionReason) {
        if (newStatus == null) {
            throw new ValidationException("Le statut est obligatoire.");
        }
        if (newStatus == REJECTED) {
            String reason = rejectionReason == null ? "" : rejectionReason.strip();
            if (reason.length() < 10 || reason.length() > 500) {
                throw new ValidationException("Le motif de rejet doit contenir entre 10 et 500 caractères.");
            }
            return reason;
        }
        if (rejectionReason != null) {
            throw new ValidationException("Le motif de rejet est réservé au statut REJECTED.");
        }
        return null;
    }

    private static ResourceNotFoundException registrationNotFound() {
        return new ResourceNotFoundException("Candidature Miss Centrafrique introuvable.");
    }

    private static ContestantRegistrationAdminResponse toAdminResponse(ContestantRegistration registration) {
        return new ContestantRegistrationAdminResponse(registration.getId(), registration.getEdition().getId(),
                registration.getUserId(), registration.getFullName(), registration.getEmail(), registration.getPhone(),
                registration.getBirthDate(), registration.getCity(), registration.getMotivation(),
                registration.getPhotoUrl(), registration.getStatus(), registration.getRejectionReason(),
                registration.getCreatedAt().toInstant(ZoneOffset.UTC));
    }

    private void validateAge(LocalDate birthDate, LocalDate today) {
        if (birthDate == null || !birthDate.isBefore(today)) {
            throw new ValidationException("La date de naissance doit être dans le passé.");
        }
        if (Period.between(birthDate, today).getYears() < minAge) {
            throw new ValidationException("La candidate doit avoir au moins " + minAge + " ans.");
        }
    }

    private static String normalizePhone(String phone) {
        if (phone == null || !phone.matches(ContestantRegistrationRequest.PHONE_PATTERN)) {
            throw new ValidationException("Le numéro de téléphone est obligatoire et doit être valide.");
        }
        String normalized = phone.replaceAll("[+\\s-]", "");
        if (normalized.isEmpty()) {
            throw new ValidationException("Le numéro de téléphone doit contenir des chiffres.");
        }
        return normalized;
    }

    private void validatePhotoUrl(String photoUrl) {
        if (photoUrl == null) {
            return;
        }
        URI uri;
        try {
            uri = URI.create(photoUrl);
        } catch (IllegalArgumentException error) {
            throw new ValidationException(INVALID_PHOTO);
        }
        String path = uri.getPath();
        boolean validTransport = localSupabase
                ? "http".equalsIgnoreCase(uri.getScheme()) && uri.getPort() == supabaseUrl.getPort()
                : "https".equalsIgnoreCase(uri.getScheme()) && (uri.getPort() == -1 || uri.getPort() == 443);
        if (!validTransport || uri.getHost() == null
                || !uri.getHost().equalsIgnoreCase(supabaseUrl.getHost())
                || uri.getRawUserInfo() != null
                || path == null || !path.startsWith(photoBucketPath) || path.length() == photoBucketPath.length()
                || path.contains("\\")
                || Arrays.stream(path.split("/")).anyMatch(segment -> segment.equals(".") || segment.equals(".."))) {
            throw new ValidationException(INVALID_PHOTO);
        }
    }
}
