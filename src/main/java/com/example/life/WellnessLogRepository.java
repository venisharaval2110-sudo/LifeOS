package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WellnessLogRepository extends JpaRepository<WellnessLog, Long> {
}