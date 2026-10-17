package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface DocumentRepository extends JpaRepository<Document, Long> {
    
    // Fetch files for a specific user
    List<Document> findByUserId(Long userId);
    List<Document> findByUserIdAndFileName(Long userId, String fileName);
    List<Document> findByUserIdAndCategory(Long userId, String category);
    long countByUserIdAndCategory(Long userId, String category);

    // 1. Count Pending Bills (For Badge)
    @Query("SELECT COUNT(d) FROM Document d WHERE d.user.id = :userId AND d.category = 'BILL' AND d.status = 'UNPAID'")
    Long countPendingBills(@Param("userId") Long userId);

    // 2. NEW: Calculate Total Money Owed (Sum of Unpaid Bills)
    @Query("SELECT SUM(d.amount) FROM Document d WHERE d.user.id = :userId AND d.category = 'BILL' AND d.status = 'UNPAID'")
    Double getTotalDue(@Param("userId") Long userId);

    // 3. Storage Calculation
    @Query("SELECT SUM(d.fileSize) FROM Document d WHERE d.user.id = :userId")
    Long getTotalStorageUsed(@Param("userId") Long userId);

    // 4. Counts for Dashboard
    @Query("SELECT COUNT(d) FROM Document d WHERE d.user.id = :userId")
    Long countDocuments(@Param("userId") Long userId);
    
    @Query("SELECT COUNT(d) FROM Document d WHERE d.user.id = :userId AND d.category = 'IMAGE'")
    Long countPhotos(@Param("userId") Long userId);
}
