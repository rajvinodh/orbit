package io.github.rajvinodh.orbit.report

import io.github.rajvinodh.orbit.domain.*
import java.io.File
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class JUnitXmlReportWriterTest {

  @TempDir lateinit var outputDir: File

  private val earlierFailure =
    TestAttempt.builder()
      .status(TestStatus.FAIL)
      .exception("java.lang.AssertionError: flaked\n\tat com.Foo.bar(Foo.kt:1)")
      .startedAt(0)
      .durationMs(1500)
      .build()

  @Test
  fun `passed on retry is written as a passing testcase with flakyFailure`() {
    val xml = write(result(TestStatus.PASS, previous = listOf(earlierFailure)))

    assertThat(xml).contains("failures=\"0\"")
    assertThat(xml).contains("<flakyFailure message=\"java.lang.AssertionError: flaked\"")
    assertThat(xml).contains("type=\"java.lang.AssertionError\"")
    assertThat(xml).contains("<stackTrace>java.lang.AssertionError: flaked")
    assertThat(xml).doesNotContain("<failure ")
  }

  @Test
  fun `failed after retries keeps the final failure plus rerunFailure per earlier attempt`() {
    val xml =
      write(
        result(
          TestStatus.FAIL,
          exception = "java.lang.IllegalStateException: final",
          previous = listOf(earlierFailure, earlierFailure),
        )
      )

    assertThat(xml).contains("failures=\"1\"")
    assertThat(xml).contains("<failure message=\"java.lang.IllegalStateException: final\"")
    assertThat(Regex("<rerunFailure ").findAll(xml).count()).isEqualTo(2)
    assertThat(xml).doesNotContain("<flakyFailure")
  }

  @Test
  fun `passing test without retries is still a self-closing testcase`() {
    val xml = write(result(TestStatus.PASS))
    assertThat(xml).contains("time=\"1.000\"/>")
    assertThat(xml).doesNotContain("flakyFailure").doesNotContain("rerunFailure")
  }

  // ── helpers ────────────────────────────────────────────────────────────

  private fun result(
    status: TestStatus,
    exception: String? = null,
    previous: List<TestAttempt> = emptyList(),
  ): TestResult =
    TestResult.builder()
      .testCase(TestCase("com.Foo", "bar"))
      .status(status)
      .exception(exception)
      .startedAt(0)
      .durationMs(1000)
      .previousAttempts(previous)
      .build()

  private fun write(tr: TestResult): String {
    val dr =
      DeviceResult.builder()
        .serial("emu-1")
        .status(DeviceStatus.COMPLETED)
        .startedAt(0)
        .durationMs(1000)
        .testResult(tr.testCase, tr)
        .build()
    val summary =
      OrbitSummary.builder()
        .title("t")
        .startedAt(0)
        .durationMs(1000)
        .orbitVersion("test")
        .executionMode(ExecutionMode.DISTRIBUTE)
        .result("emu-1", dr)
        .build()
    JUnitXmlReportWriter().write(summary, outputDir)
    return File(outputDir, "junit/TEST-emu-1.xml").readText()
  }
}
