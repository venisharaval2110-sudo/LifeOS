package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PhysicalAssetRepository extends JpaRepository<PhysicalAsset, Long> {
    List<PhysicalAsset> findByUserId(Long userId);
}