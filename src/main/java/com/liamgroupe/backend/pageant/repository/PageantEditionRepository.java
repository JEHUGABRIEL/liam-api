package com.liamgroupe.backend.pageant.repository;

import com.liamgroupe.backend.pageant.entity.PageantEdition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PageantEditionRepository extends JpaRepository<PageantEdition, Long> {

    Optional<PageantEdition> findByYear(Integer year);

    Optional<PageantEdition> findFirstByRegistrationOpenTrue();

    boolean existsByRegistrationOpenTrue();
}
