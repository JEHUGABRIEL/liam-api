package com.liamgroupe.backend.pageant.repository;

import com.liamgroupe.backend.pageant.entity.ContestantRegistration;
import com.liamgroupe.backend.pageant.entity.RegistrationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContestantRegistrationRepository extends JpaRepository<ContestantRegistration, Long> {

    boolean existsByEditionIdAndPhone(Long editionId, String phone);

    boolean existsByEditionIdAndEmail(Long editionId, String email);

    Page<ContestantRegistration> findByEditionIdAndStatus(Long editionId, RegistrationStatus status, Pageable pageable);

    Page<ContestantRegistration> findByEditionId(Long editionId, Pageable pageable);

    Page<ContestantRegistration> findByStatus(RegistrationStatus status, Pageable pageable);

    List<ContestantRegistration> findByEditionIdAndStatusOrderByCreatedAtAsc(Long editionId, RegistrationStatus status);
}
