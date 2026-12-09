package io.github.rajvinodh.orbit.execution;

import com.android.ddmlib.IDevice;
import com.android.ddmlib.testrunner.ITestRunListener;
import com.android.ddmlib.testrunner.RemoteAndroidTestRunner;
import io.github.rajvinodh.orbit.domain.TestResult;
import io.github.rajvinodh.orbit.execution.actions.PostTestAction;
import io.github.rajvinodh.orbit.execution.actions.PreTestAction;
import io.github.rajvinodh.orbit.listener.RecentTestOutcomeProvider;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class TestExecutionPipeline {

  private final List<PreTestAction> preActions;
  private final List<PostTestAction> postActions;
  private final RetryPolicy retryPolicy;

  public TestExecutionPipeline(
      List<PreTestAction> preActions, List<PostTestAction> postActions, RetryPolicy retryPolicy) {
    this.preActions = preActions;
    this.postActions = postActions;
    this.retryPolicy = retryPolicy;
  }

  /**
   * Runs the test, retrying per the {@link RetryPolicy}.
   *
   * @return one result per attempt, oldest first; the last one is the final outcome. Empty if the
   *     instrumentation never reported a result.
   */
  public List<TestResult> execute(
      IDevice device,
      TestExecutionContext ctx,
      RemoteAndroidTestRunner runner,
      Collection<ITestRunListener> listeners,
      RecentTestOutcomeProvider outcomeProvider)
      throws Exception {
    List<TestResult> attempts = new ArrayList<>();
    int attempt = 0;
    TestResult result;
    do {
      ctx = ctx.withAttemptNumber(attempt);

      boolean failed;
      try {
        for (PreTestAction action : preActions) {
          action.before(device, ctx);
        }
        runner.run(listeners);
        failed = outcomeProvider.didRecentTestFail();
      } catch (Exception e) {
        // Post-actions own cleanup (e.g. stopping scrcpy) — they must run even when a pre-action
        // or the runner blew up, typically because the device dropped mid-test.
        runPostActionsAfterFailure(device, ctx, e);
        throw e;
      }

      for (PostTestAction action : postActions) {
        action.after(device, ctx, failed);
      }

      TestResult latest = outcomeProvider.getLastResult();
      // A run that never reported testEnded leaves the previous attempt's result in place.
      result = attempts.isEmpty() || latest != attempts.get(attempts.size() - 1) ? latest : null;
      if (result != null) attempts.add(result);
      attempt++;
    } while (retryPolicy.shouldRetry(ctx, result));
    return attempts;
  }

  /** Runs every post-action with failed=true; their errors are attached to {@code primary}. */
  private void runPostActionsAfterFailure(
      IDevice device, TestExecutionContext ctx, Exception primary) {
    for (PostTestAction action : postActions) {
      try {
        action.after(device, ctx, true);
      } catch (Exception cleanupError) {
        primary.addSuppressed(cleanupError);
      }
    }
  }
}
