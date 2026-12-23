package com.aquasentinel.servicefacturation.repository;

import com.aquasentinel.servicefacturation.entity.TariffPlan;
import com.aquasentinel.servicefacturation.enums.TariffCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.Optional;

public interface TariffPlanRepository extends JpaRepository<TariffPlan, Long> {

    // Plan actif le plus récent pour une catégorie, applicable à une date donnée
    Optional<TariffPlan> findFirstByCategoryAndActiveTrueAndValidFromLessThanEqualOrderByValidFromDesc(
            TariffCategory category, LocalDate date);
}
