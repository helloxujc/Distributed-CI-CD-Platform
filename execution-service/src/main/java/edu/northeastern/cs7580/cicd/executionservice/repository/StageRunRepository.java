package edu.northeastern.cs7580.cicd.executionservice.repository;

import edu.northeastern.cs7580.cicd.executionservice.entity.StageRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StageRunRepository extends JpaRepository<StageRunEntity, Long> {
}
