package edu.northeastern.cs7580.cicd.executionservice.repository;

import edu.northeastern.cs7580.cicd.executionservice.entity.PipelineEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PipelineRepository extends JpaRepository<PipelineEntity, Long> {
  Optional<PipelineEntity> findByRepoIdAndPipelineName(String repoId, String pipelineName);
}
