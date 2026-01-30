package edu.northeastern.cs7580.cicd.pipeline;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.northeastern.cs7580.cicd.common.error.ValidationError;

class NeedsValidatorTest {

  private final NeedsValidator validator = new NeedsValidator();

  private static final class TestJob implements JobView {

    private final String name;

    private final String stage;

    private final List<String> needs;

    private TestJob(String name, String stage, List<String> needs) {
      this.name = name;
      this.stage = stage;
      this.needs = needs;
    }

    @Override
    public String name() {
      return name;
    }

    @Override
    public String stage() {
      return stage;
    }

    @Override
    public List<String> needs() {
      return needs;
    }
  }

  private static Set<String> codes(List<ValidationError> errors) {
    return errors.stream()
        .map(ValidationError::getCode)
        .collect(Collectors.toSet());
  }

  @Test
  void noNeedsKeyIsValid() {
    List<JobView> jobs = List.of(
        new TestJob("J1", "build", null),
        new TestJob("J2", "build", null)
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);

    assertTrue(errors.isEmpty());
  }

  @Test
  void emptyNeedsListIsError() {
    List<JobView> jobs = List.of(
        new TestJob("J1", "build", List.of())
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);

    assertTrue(codes(errors).contains("NEEDS_EMPTY"));
  }

  @Test
  void unknownJobInNeedsIsError() {
    List<JobView> jobs = List.of(
        new TestJob("J1", "build", List.of("UNKNOWN")),
        new TestJob("J2", "build", null)
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);

    assertTrue(codes(errors).contains("NEEDS_UNDEFINED_JOB"));
  }

  @Test
  void crossStageNeedsIsError() {
    List<JobView> jobs = List.of(
        new TestJob("buildJob", "build", List.of("deployJob")),
        new TestJob("deployJob", "deploy", null)
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);

    assertTrue(codes(errors).contains("NEEDS_CROSS_STAGE"));
  }

  @Test
  void cycleWithinSameStageIsError() {
    List<JobView> jobs = List.of(
        new TestJob("J1", "test", List.of("J2")),
        new TestJob("J2", "test", List.of("J3")),
        new TestJob("J3", "test", List.of("J1"))
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);

    assertTrue(codes(errors).contains("NEEDS_CYCLE"));
  }

  @Test
  void cycleAcrossStagesIsNotReportedAsCycleButCrossStageIsError() {
    List<JobView> jobs = List.of(
        new TestJob("J1", "stageA", List.of("J2")),
        new TestJob("J2", "stageB", List.of("J1"))
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);
    Set<String> errorCodes = codes(errors);

    assertTrue(errorCodes.contains("NEEDS_CROSS_STAGE"));
    assertFalse(errorCodes.contains("NEEDS_CYCLE"));
  }

  @Test
  void multipleIssuesAreAllReported() {
    List<JobView> jobs = List.of(
        new TestJob("J1", "build", List.of()),
        new TestJob("J2", "build", List.of("UNKNOWN")),
        new TestJob("J3", "test", List.of("J4")),
        new TestJob("J4", "test", List.of("J3"))
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);
    Set<String> errorCodes = codes(errors);

    assertTrue(errorCodes.contains("NEEDS_EMPTY"));
    assertTrue(errorCodes.contains("NEEDS_UNDEFINED_JOB"));
    assertTrue(errorCodes.contains("NEEDS_CYCLE"));
  }

  @Test
  void cycleMessageContainsArrowButDoesNotAssertExactFormat() {
    List<JobView> jobs = List.of(
        new TestJob("A", "s1", List.of("B")),
        new TestJob("B", "s1", List.of("A"))
    );

    List<ValidationError> errors = validator.validateNeeds(jobs);

    ValidationError cycleErr = errors.stream()
        .filter(e -> "NEEDS_CYCLE".equals(e.getCode()))
        .findFirst()
        .orElseThrow(AssertionError::new);

    assertTrue(cycleErr.getMessage().contains("->"));
  }
}



