package edu.northeastern.cs7580.cicd.executionservice.entity;

import static org.assertj.core.api.Assertions.assertThat;

import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class PipelineRunEntityTest {

  private static final String GIT_BRANCH = "main";
  private static final String GIT_HASH   = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2";

  @Test
  void builder_shouldSetAllFields() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineRunEntity entity = PipelineRunEntity.builder()
        .id(1L)
        .pipelineId(10L)
        .runNo(3)
        .status(ExecutionStatus.RUNNING)
        .gitBranch(GIT_BRANCH)
        .gitHash(GIT_HASH)
        .startTime(now)
        .endTime(null)
        .createdAt(now)
        .updatedAt(now)
        .build();

    assertThat(entity.getId()).isEqualTo(1L);
    assertThat(entity.getPipelineId()).isEqualTo(10L);
    assertThat(entity.getRunNo()).isEqualTo(3);
    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.RUNNING);
    assertThat(entity.getGitBranch()).isEqualTo(GIT_BRANCH);
    assertThat(entity.getGitHash()).isEqualTo(GIT_HASH);
    assertThat(entity.getStartTime()).isEqualTo(now);
    assertThat(entity.getEndTime()).isNull();
    assertThat(entity.getCreatedAt()).isEqualTo(now);
    assertThat(entity.getUpdatedAt()).isEqualTo(now);
  }

  @Test
  void noArgsConstructor_shouldCreateEmptyEntity() {
    PipelineRunEntity entity = new PipelineRunEntity();

    assertThat(entity.getId()).isNull();
    assertThat(entity.getPipelineId()).isNull();
    assertThat(entity.getRunNo()).isNull();
    assertThat(entity.getStatus()).isNull();
    assertThat(entity.getGitBranch()).isNull();
    assertThat(entity.getGitHash()).isNull();
    assertThat(entity.getStartTime()).isNull();
    assertThat(entity.getEndTime()).isNull();
  }

  @Test
  void setter_shouldUpdateStatusToSuccess() {
    PipelineRunEntity entity = buildRunningEntity();
    OffsetDateTime endTime = OffsetDateTime.now();

    entity.setStatus(ExecutionStatus.SUCCESS);
    entity.setEndTime(endTime);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
    assertThat(entity.getEndTime()).isEqualTo(endTime);
  }

  @Test
  void setter_shouldUpdateStatusToFailed() {
    PipelineRunEntity entity = buildRunningEntity();

    entity.setStatus(ExecutionStatus.FAILED);
    entity.setEndTime(OffsetDateTime.now());

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.FAILED);
    assertThat(entity.getEndTime()).isNotNull();
  }

  @Test
  void runNo_shouldBeNullByDefault() {
    // run_no is assigned by DB trigger — not set by application on INSERT
    PipelineRunEntity entity = PipelineRunEntity.builder()
        .pipelineId(1L)
        .status(ExecutionStatus.RUNNING)
        .gitBranch(GIT_BRANCH)
        .gitHash(GIT_HASH)
        .startTime(OffsetDateTime.now())
        .createdAt(OffsetDateTime.now())
        .updatedAt(OffsetDateTime.now())
        .build();

    assertThat(entity.getRunNo()).isNull();
  }

  @Test
  void equals_shouldBeEqualForSameFields() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineRunEntity entity1 = PipelineRunEntity.builder()
        .id(1L).pipelineId(10L).runNo(1).status(ExecutionStatus.SUCCESS)
        .gitBranch(GIT_BRANCH).gitHash(GIT_HASH)
        .startTime(now).createdAt(now).updatedAt(now)
        .build();

    PipelineRunEntity entity2 = PipelineRunEntity.builder()
        .id(1L).pipelineId(10L).runNo(1).status(ExecutionStatus.SUCCESS)
        .gitBranch(GIT_BRANCH).gitHash(GIT_HASH)
        .startTime(now).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isEqualTo(entity2);
    assertThat(entity1.hashCode()).isEqualTo(entity2.hashCode());
  }

  @Test
  void equals_shouldNotBeEqualForDifferentRunNo() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineRunEntity entity1 = PipelineRunEntity.builder()
        .id(1L).pipelineId(10L).runNo(1).status(ExecutionStatus.SUCCESS)
        .gitBranch(GIT_BRANCH).gitHash(GIT_HASH)
        .startTime(now).createdAt(now).updatedAt(now)
        .build();

    PipelineRunEntity entity2 = PipelineRunEntity.builder()
        .id(1L).pipelineId(10L).runNo(2).status(ExecutionStatus.SUCCESS)
        .gitBranch(GIT_BRANCH).gitHash(GIT_HASH)
        .startTime(now).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isNotEqualTo(entity2);
  }

  @Test
  void toString_shouldContainKeyFields() {
    PipelineRunEntity entity = buildRunningEntity();

    String result = entity.toString();

    assertThat(result).contains("RUNNING");
    assertThat(result).contains(GIT_BRANCH);
  }

  // ── helpers ────────────────────────────────────────────────────────────────

  private PipelineRunEntity buildRunningEntity() {
    OffsetDateTime now = OffsetDateTime.now();
    return PipelineRunEntity.builder()
        .id(1L)
        .pipelineId(10L)
        .status(ExecutionStatus.RUNNING)
        .gitBranch(GIT_BRANCH)
        .gitHash(GIT_HASH)
        .startTime(now)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}