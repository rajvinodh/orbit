package io.github.rajvinodh.orbit.execution;

import io.github.rajvinodh.orbit.domain.TestResult;

@FunctionalInterface
public interface RetryPolicy {
  RetryPolicy NONE = (ctx, result) -> false;

  /**
   * @param ctx the attempt that just finished ({@code attemptNumber} is 0 for the first run)
   * @param result that attempt's result, or null if the instrumentation produced none
   */
  boolean shouldRetry(TestExecutionContext ctx, TestResult result);

  /**
   * Re-runs a test that ended in FAIL, up to {@code maxRetries} more times. Assumption failures and
   * ignored tests are never retried: they are deterministic, not flaky.
   */
  static RetryPolicy onFailure(int maxRetries) {
    if (maxRetries < 0) {
      throw new IllegalArgumentException("retries must be >= 0, was " + maxRetries);
    }
    if (maxRetries == 0) return NONE;
    return (ctx, result) ->
        result != null && result.isFailed() && ctx.getAttemptNumber() < maxRetries;
  }
}
