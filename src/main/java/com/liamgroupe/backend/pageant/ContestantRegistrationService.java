package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.ContestantRegistrationRequest;
import com.liamgroupe.backend.pageant.dto.ContestantRegistrationResponse;
import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.repository.ContestantRegistrationRepository;
import com.liamgroupe.backend.shared.config.SupabaseProperties;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ValidationException;
import com.liamgroupe.backend.shared.security.CurrentUserProvider;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.Arrays;

@Service
public class ContestantRegistrationService {

    private static final ZoneId BANGUI = ZoneId.of("Africa/Bangui");
    private static final String PHOTO_BUCKET_PATH = "/storage/v1/object/public/pageant-photos/";
    private static final String INVALID_PHOTO = "L’URL de la photo doit désigner un fichier du bucket pageant-photos.";
    private static final String PHONE_CONFLICT = "Une inscription existe déjà pour ce numéro de téléphone";
    private static final String EMAIL_CONFLICT = "Une inscription existe déjà pour cet email";

    private final PageantEditionService editions;
    private final ContestantRegistrationRepository registrations;
    private final CurrentUserProvider currentUser;
    private final URI supabaseUrl;
    private final int minAge;
    private final Clock clock;

    @Autowired
    public ContestantRegistrationService(PageantEditionService editions,
            ContestantRegistrationRepository registrations, CurrentUserProvider currentUser,
            SupabaseProperties supabase, @Value("${liam.pageant.min-age}") int minAge) {
        this(editions, registrations, currentUser, supabase.url(), minAge, Clock.systemUTC());
    }

    ContestantRegistrationService(PageantEditionService editions, ContestantRegistrationRepository registrations,
            CurrentUserProvider currentUser, URI supabaseUrl, int minAge, Clock clock) {
        this.editions = editions;
        this.registrations = registrations;
        this.currentUser = currentUser;
        this.supabaseUrl = supabaseUrl;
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
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                || !uri.getHost().equalsIgnoreCase(supabaseUrl.getHost())
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)
                || path == null || !path.startsWith(PHOTO_BUCKET_PATH) || path.length() == PHOTO_BUCKET_PATH.length()
                || path.contains("\\")
                || Arrays.stream(path.split("/")).anyMatch(segment -> segment.equals(".") || segment.equals(".."))) {
            throw new ValidationException(INVALID_PHOTO);
        }
    }
}
