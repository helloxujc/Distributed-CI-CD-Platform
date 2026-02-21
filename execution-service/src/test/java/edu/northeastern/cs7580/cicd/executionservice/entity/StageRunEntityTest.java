package edu.northeastern.cs7580.cicd.executionservice.entity;

import static org.assertj.core.api.Assertions.assertThat;

import edu.northeastern.cs7580.cicd.executionservice.model.ExecutionStatus;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class StageRunEntityTest {

  @Test
  void builder_shouldSetAllFields() {
    OffsetDateTime now = OffsetDateTime.now();

    StageRunEntity entity = StageRunEntity.builder()
        .id(1L)
        .pipelineRunId(10L)
        .stageName("build")
        .status(ExecutionStatus.RUNNING)
        .startTime(now)
        .endTime(null)
        .createdAt(now)
        .updatedAt(now)
        .build();

    assertThat(entity.getId()).isEqualTo(1L);
    assertThat(entity.getPipelineRunId()).isEqualTo(10L);
    assertThat(entity.getStageName()).isEqualTo("build");
    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.RUNNING);
    assertThat(entity.getStartTime()).isEqualTo(now);
    assertThat(entity.getEndTime()).isNull();
    assertThat(entity.getCreatedAt()).isEqualTo(now);
    assertThat(entity.getUpdatedAt()).isEqualTo(now);
  }

  @Test
  void noArgsConstructor_shouldCreateEmptyEntity() {
    StageRunEntity entity = new StageRunEntity();

    assertThat(entity.getId()).isNull();
    assertThat(entity.getPipelineRunId()).isNull();
    assertThat(entity.getStageName()).isNull();
    assertThat(entity.getStatus()).isNull();
    assertThat(entity.getStartTime()).isNull();
    assertThat(entity.getEndTime()).isNull();
  }

  @Test
  void setter_shouldUpdateStatusToSuccess() {
    StageRunEntity entity = buildRunningEntity();
    OffsetDateTime endTime = OffsetDateTime.now();

    entity.setStatus(ExecutionStatus.SUCCESS);
    entity.setEndTime(endTime);

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.SUCCESS);
    assertThat(entity.getEndTime()).isEqualTo(endTime);
  }

  @Test
  void setter_shouldUpdateStatusToFailed() {
    StageRunEntity entity = buildRunningEntity();

    entity.setStatus(ExecutionStatus.FAILED);
    entity.setEndTime(OffsetDateTime.now());

    assertThat(entity.getStatus()).isEqualTo(ExecutionStatus.FAILED);
    assertThat(entity.getEndTime()).isNotNull();
  }

  @Test
  void endTime_shouldBeNullWhileRunning() {
    StageRunEntity entity = buildRunningEntity();

    assertThat(entity.getEndTime()).isNull();
  }

  @Test
  void equals_shouldBeEqualForSameFields() {
    OffsetDateTime now = OffsetDateTime.now();

    StageRunEntity entity1 = StageRunEntity.builder()
        .id(1L).pipelineRunId(10L).stageName("build")
        .status(ExecutionStatus.SUCCESS).startTime(now).createdAt(now).updatedAt(now)
        .build();

    StageRunEntity entity2 = StageRunEntity.builder()
        .id(1L).pipelineRunId(10L).stageName("build")
        .status(ExecutionStatus.SUCCESS).startTime(now).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isEqualTo(entity2);
    assertThat(entity1.hashCode()).isEqualTo(entity2.hashCode());
  }

  @Test
  void equals_shouldNotBeEqualForDifferentStageName() {
    OffsetDateTime now = OffsetDateTime.now();

    StageRunEntity entity1 = StageRunEntity.builder()
        .id(1L).pipelineRunId(10L).stageName("build")
        .status(ExecutionStatus.SUCCESS).startTime(now).createdAt(now).updatedAt(now)
        .build();

    StageRunEntity entity2 = StageRunEntity.builder()
        .id(1L).pipelineRunId(10L).stageName("test")
        .status(ExecutionStatus.SUCCESS).startTime(now).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isNotEqualTo(entity2);
  }

  @Test
  void toString_shouldContainKeyFields() {
    StageRunEntity entity = buildRunningEntity();

    String result = entity.toString();

    assertThat(result).contains("build");
    assertThat(result).contains("RUNNING");
  }

  // ── helpers ────────────────────────────────────────────────────────────────

  private StageRunEntity buildRunningEntity() {
    OffsetDateTime now = OffsetDateTime.now();
    return StageRunEntity.builder()
        .id(1L)
        .pipelineRunId(10L)
        .stageName("build")
        .status(ExecutionStatus.RUNNING)
        .startTime(now)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}