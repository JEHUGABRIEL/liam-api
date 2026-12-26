package com.liamgroupe.backend.pageant.repository;

import com.liamgroupe.backend.pageant.entity.PageantEdition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface PageantEditionRepository extends JpaRepository<PageantEdition, Long> {

    Optional<PageantEdition> findByYear(Integer year);

    Optional<PageantEdition> findFirstByRegistrationOpenTrue();

    boolean existsByRegistrationOpenTrue();

    @Modifying
    @Query(value = "LOCK TABLE pageant_edition IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void lockForEditionUpdate();
}
