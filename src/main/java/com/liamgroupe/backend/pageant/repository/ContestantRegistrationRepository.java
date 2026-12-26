package com.liamgroupe.backend.pageant.repository;

import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContestantRegistrationRepository extends JpaRepository<ContestantRegistration, Long> {

    boolean existsByEditionIdAndPhone(Long editionId, String phone);

    boolean existsByEditionIdAndEmail(Long editionId, String email);

    Page<ContestantRegistration> findByEditionIdAndStatus(Long editionId, RegistrationStatus status, Pageable pageable);

    Page<ContestantRegistration> findByEditionId(Long editionId, Pageable pageable);

    Page<ContestantRegistration> findByStatus(RegistrationStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select registration from ContestantRegistration registration where registration.id = :id")
    Optional<ContestantRegistration> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select registration from ContestantRegistration registration
            where registration.edition.id = :editionId and registration.status = :status
            order by registration.createdAt asc, registration.id asc
            """)
    List<ContestantRegistration> findByEditionIdAndStatusOrderByCreatedAtAsc(
            @Param("editionId") Long editionId, @Param("status") RegistrationStatus status);
}
