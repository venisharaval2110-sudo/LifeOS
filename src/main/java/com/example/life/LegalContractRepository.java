package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LegalContractRepository extends JpaRepository<LegalContract, Long> {

    List<LegalContract> findByUserIdOrderByUploadTimeDesc(Long userId);

    Optional<LegalContract> findByIdAndUserId(Long id, Long userId);

    Optional<LegalContract> findByContractUuidAndUserId(String contractUuid, Long userId);

    Optional<LegalContract> findByUserIdAndOriginalFileName(Long userId, String originalFileName);

    Optional<LegalContract> findByUserIdAndSourceDocumentId(Long userId, Long sourceDocumentId);

    List<LegalContract> findByIdInAndUserId(List<Long> ids, Long userId);

    long countByUserId(Long userId);
}
