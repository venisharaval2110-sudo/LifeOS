package com.example.life;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TaskRepository extends JpaRepository<Task, Long> {
    // Particular login karela user na j tasks shodhhva mate
    List<Task> findByUserId(Long userId);
}