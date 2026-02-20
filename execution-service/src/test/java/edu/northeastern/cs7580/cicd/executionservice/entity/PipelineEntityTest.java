package edu.northeastern.cs7580.cicd.executionservice.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class PipelineEntityTest {

  private static final String REPO_ID =
      "a3f1c2d4e5b6a3f1c2d4e5b6a3f1c2d4e5b6a3f1c2d4e5b6a3f1c2d4e5b6a3f1";
  private static final String GIT_REPO = "https://github.com/org/repo.git";
  private static final String PIPELINE_NAME = "deploy-prod";

  @Test
  void builder_shouldSetAllFields() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineEntity entity = PipelineEntity.builder()
        .id(1L)
        .repoId(REPO_ID)
        .pipelineName(PIPELINE_NAME)
        .gitRepo(GIT_REPO)
        .createdAt(now)
        .updatedAt(now)
        .build();

    assertThat(entity.getId()).isEqualTo(1L);
    assertThat(entity.getRepoId()).isEqualTo(REPO_ID);
    assertThat(entity.getPipelineName()).isEqualTo(PIPELINE_NAME);
    assertThat(entity.getGitRepo()).isEqualTo(GIT_REPO);
    assertThat(entity.getCreatedAt()).isEqualTo(now);
    assertThat(entity.getUpdatedAt()).isEqualTo(now);
  }

  @Test
  void noArgsConstructor_shouldCreateEmptyEntity() {
    PipelineEntity entity = new PipelineEntity();

    assertThat(entity.getId()).isNull();
    assertThat(entity.getRepoId()).isNull();
    assertThat(entity.getPipelineName()).isNull();
    assertThat(entity.getGitRepo()).isNull();
    assertThat(entity.getCreatedAt()).isNull();
    assertThat(entity.getUpdatedAt()).isNull();
  }

  @Test
  void setter_shouldUpdatePipelineName() {
    PipelineEntity entity = buildValidEntity();

    entity.setPipelineName("run-tests");

    assertThat(entity.getPipelineName()).isEqualTo("run-tests");
  }

  @Test
  void setter_shouldUpdateUpdatedAt() {
    PipelineEntity entity = buildValidEntity();
    OffsetDateTime later = OffsetDateTime.now().plusSeconds(10);

    entity.setUpdatedAt(later);

    assertThat(entity.getUpdatedAt()).isEqualTo(later);
  }

  @Test
  void equals_shouldBeEqualForSameFields() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineEntity entity1 = PipelineEntity.builder()
        .id(1L).repoId(REPO_ID).pipelineName(PIPELINE_NAME)
        .gitRepo(GIT_REPO).createdAt(now).updatedAt(now)
        .build();

    PipelineEntity entity2 = PipelineEntity.builder()
        .id(1L).repoId(REPO_ID).pipelineName(PIPELINE_NAME)
        .gitRepo(GIT_REPO).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isEqualTo(entity2);
    assertThat(entity1.hashCode()).isEqualTo(entity2.hashCode());
  }

  @Test
  void equals_shouldNotBeEqualForDifferentRepoId() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineEntity entity1 = PipelineEntity.builder()
        .id(1L).repoId(REPO_ID).pipelineName(PIPELINE_NAME)
        .gitRepo(GIT_REPO).createdAt(now).updatedAt(now)
        .build();

    PipelineEntity entity2 = PipelineEntity.builder()
        .id(1L).repoId("different-repo-id").pipelineName(PIPELINE_NAME)
        .gitRepo(GIT_REPO).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isNotEqualTo(entity2);
  }

  @Test
  void equals_shouldNotBeEqualForDifferentPipelineName() {
    OffsetDateTime now = OffsetDateTime.now();

    PipelineEntity entity1 = PipelineEntity.builder()
        .id(1L).repoId(REPO_ID).pipelineName("deploy-prod")
        .gitRepo(GIT_REPO).createdAt(now).updatedAt(now)
        .build();

    PipelineEntity entity2 = PipelineEntity.builder()
        .id(1L).repoId(REPO_ID).pipelineName("run-tests")
        .gitRepo(GIT_REPO).createdAt(now).updatedAt(now)
        .build();

    assertThat(entity1).isNotEqualTo(entity2);
  }

  @Test
  void toString_shouldContainKeyFields() {
    PipelineEntity entity = buildValidEntity();

    String result = entity.toString();

    assertThat(result).contains(PIPELINE_NAME);
    assertThat(result).contains(GIT_REPO);
  }

  // ── helpers ────────────────────────────────────────────────────────────────

  private PipelineEntity buildValidEntity() {
    OffsetDateTime now = OffsetDateTime.now();
    return PipelineEntity.builder()
        .id(1L)
        .repoId(REPO_ID)
        .pipelineName(PIPELINE_NAME)
        .gitRepo(GIT_REPO)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }
}