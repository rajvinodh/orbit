package io.github.rajvinodh.orbit.execution

import io.github.rajvinodh.orbit.domain.TestCase
import io.github.rajvinodh.orbit.domain.TestResult
import io.github.rajvinodh.orbit.domain.TestStatus
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class RetryPolicyTest {

  private val test = TestCase("com.Foo", "bar")

  private fun ctx(attempt: Int) =
    TestExecutionContext.builder()
      .testCase(test)
      .deviceSerial("emu-1")
      .externalStorage("/sdcard")
      .attemptNumber(attempt)
      .build()

  private fun result(status: TestStatus) =
    TestResult.builder().testCase(test).status(status).startedAt(0).durationMs(1).build()

  @Test
  fun `onFailure retries FAIL until maxRetries extra attempts have run`() {
    val policy = RetryPolicy.onFailure(2)
    assertThat(policy.shouldRetry(ctx(0), result(TestStatus.FAIL))).isTrue()
    assertThat(policy.shouldRetry(ctx(1), result(TestStatus.FAIL))).isTrue()
    assertThat(policy.shouldRetry(ctx(2), result(TestStatus.FAIL))).isFalse()
  }

  @Test
  fun `onFailure never retries PASS, IGNORED or ASSUMPTION_FAILURE`() {
    val policy = RetryPolicy.onFailure(3)
    listOf(TestStatus.PASS, TestStatus.IGNORED, TestStatus.ASSUMPTION_FAILURE).forEach {
      assertThat(policy.shouldRetry(ctx(0), result(it))).describedAs(it.name).isFalse()
    }
  }

  @Test
  fun `onFailure does not retry when the run produced no result`() {
    assertThat(RetryPolicy.onFailure(3).shouldRetry(ctx(0), null)).isFalse()
  }

  @Test
  fun `onFailure(0) is NONE and negative counts are rejected`() {
    assertThat(RetryPolicy.onFailure(0)).isSameAs(RetryPolicy.NONE)
    assertThatThrownBy { RetryPolicy.onFailure(-1) }
      .isInstanceOf(IllegalArgumentException::class.java)
  }
}
