package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TrialSimulationOverrideRepository extends JpaRepository<TrialSimulationOverride, Long> {

    Optional<TrialSimulationOverride> findByUserIdAndActiveTrue(Long userId);

    Optional<TrialSimulationOverride> findByUserEmailAndActiveTrue(String userEmail);

    List<TrialSimulationOverride> findAllByActiveTrue();

    List<TrialSimulationOverride> findByUserIdOrderByActivatedAtDesc(Long userId);

    List<TrialSimulationOverride> findTop25ByOrderByActivatedAtDesc();
}
