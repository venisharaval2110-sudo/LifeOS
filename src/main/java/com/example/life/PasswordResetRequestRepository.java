package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface PasswordResetRequestRepository extends JpaRepository<PasswordResetRequest, Long> {
    List<PasswordResetRequest> findByStatusOrderByRequestedAtDesc(String status);
    List<PasswordResetRequest> findAllByOrderByRequestedAtDesc();
    Optional<PasswordResetRequest> findTopByEmailOrderByRequestedAtDesc(String email);
    List<PasswordResetRequest> findByEmailOrderByRequestedAtDesc(String email);
}
