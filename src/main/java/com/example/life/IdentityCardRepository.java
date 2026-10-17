package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface IdentityCardRepository extends JpaRepository<IdentityCard, Long> {
    List<IdentityCard> findByUserId(Long userId);
}