package com.liamgroupe.backend.pageant;

import com.liamgroupe.backend.pageant.dto.CreateEditionRequest;
import com.liamgroupe.backend.pageant.dto.PageantEditionAdminResponse;
import com.liamgroupe.backend.pageant.dto.PageantEditionPublicResponse;
import com.liamgroupe.backend.pageant.dto.UpdateEditionRequest;
import com.liamgroupe.backend.pageant.entity.PageantEdition;
import com.liamgroupe.backend.pageant.repository.PageantEditionRepository;
import com.liamgroupe.backend.shared.exception.BusinessRuleException;
import com.liamgroupe.backend.shared.exception.ConflictException;
import com.liamgroupe.backend.shared.exception.ResourceNotFoundException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;

@Service
public class PageantEditionService {

    private final PageantEditionRepository editions;

    public PageantEditionService(PageantEditionRepository editions) {
        this.editions = editions;
    }

    @Transactional(readOnly = true)
    public PageantEditionPublicResponse getCurrentOpenEdition() {
        var edition = editions.findFirstByRegistrationOpenTrue()
                .orElseThrow(() -> new ResourceNotFoundException("NO_OPEN_EDITION",
                        "Aucune édition de Miss Centrafrique n’est ouverte aux inscriptions."));
        return new PageantEditionPublicResponse(edition.getId(), edition.getYear(), edition.getTitle(),
                edition.getRegistrationDeadline(), edition.isRegistrationOpen());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public PageantEdition getCurrentOpenEditionForRegistration() {
        return editions.findFirstForRegistrationByRegistrationOpenTrue()
                .orElseThrow(() -> new BusinessRuleException("Les inscriptions sont fermées"));
    }

    @Transactional(readOnly = true)
    public Page<PageantEditionAdminResponse> listEditions(int page, int size) {
        return editions.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "year")))
                .map(PageantEditionService::toAdminResponse);
    }

    @Transactional
    public PageantEditionAdminResponse createEdition(CreateEditionRequest request) {
        var year = request.year();
        if (editions.findByYear(year).isPresent()) {
            throw duplicateYear(year);
        }
        var edition = new PageantEdition(year, request.title(), request.registrationDeadline());
        try {
            return toAdminResponse(editions.saveAndFlush(edition));
        } catch (DataIntegrityViolationException error) {
            if (error.getCause() instanceof ConstraintViolationException constraint
                    && "23505".equals(constraint.getSQLState())
                    && "pageant_edition_year_key".equals(constraint.getConstraintName())) {
                throw duplicateYear(year);
            }
            throw error;
        }
    }

    @Transactional
    public PageantEditionAdminResponse updateEdition(Long id, UpdateEditionRequest request) {
        var edition = lockAndFind(id);
        edition.setTitle(request.title());
        edition.setRegistrationDeadline(request.registrationDeadline());
        editions.flush();
        return toAdminResponse(edition);
    }

    @Transactional
    public PageantEditionAdminResponse openEdition(Long id) {
        var edition = lockAndFind(id);
        if (!edition.isRegistrationOpen() && editions.existsByRegistrationOpenTrue()) {
            throw new BusinessRuleException("Une autre édition est déjà ouverte aux inscriptions.");
        }
        edition.setRegistrationOpen(true);
        editions.flush();
        return toAdminResponse(edition);
    }

    @Transactional
    public PageantEditionAdminResponse closeEdition(Long id) {
        var edition = lockAndFind(id);
        edition.setRegistrationOpen(false);
        editions.flush();
        return toAdminResponse(edition);
    }

    private PageantEdition lockAndFind(Long id) {
        // Lock before reading so concurrent updates cannot overwrite the open state.
        editions.lockForEditionUpdate();
        return editions.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Édition Miss Centrafrique introuvable."));
    }

    private static ConflictException duplicateYear(int year) {
        return new ConflictException("Une édition existe déjà pour l’année " + year + ".");
    }

    private static PageantEditionAdminResponse toAdminResponse(PageantEdition edition) {
        return new PageantEditionAdminResponse(edition.getId(), edition.getYear(), edition.getTitle(),
                edition.getRegistrationDeadline(), edition.isRegistrationOpen(),
                edition.getCreatedAt().toInstant(ZoneOffset.UTC), edition.getUpdatedAt().toInstant(ZoneOffset.UTC));
    }
}
