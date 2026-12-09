package io.github.rajvinodh.orbit.domain;

import lombok.Builder;
import lombok.Value;
import org.jetbrains.annotations.Nullable;

/** One earlier, failed run of a test that was then retried. The final run is the TestResult. */
@Value
@Builder
public class TestAttempt {
  TestStatus status;
  @Nullable String exception;
  long startedAt;
  long durationMs;

  public static TestAttempt from(TestResult result) {
    return TestAttempt.builder()
        .status(result.getStatus())
        .exception(result.getException())
        .startedAt(result.getStartedAt())
        .durationMs(result.getDurationMs())
        .build();
  }
}
