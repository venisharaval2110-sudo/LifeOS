package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface SecurityLogRepository extends JpaRepository<SecurityLog, Long> {
    
    // Aa function User na last 5 logs descending order ma lavshe
    List<SecurityLog> findTop5ByUserIdOrderByTimestampDesc(Long userId);

    List<SecurityLog> findAllByOrderByTimestampDesc();
}