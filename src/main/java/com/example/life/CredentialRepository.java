package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CredentialRepository extends JpaRepository<Credential, Long> {
    List<Credential> findByUserId(Long userId);
}