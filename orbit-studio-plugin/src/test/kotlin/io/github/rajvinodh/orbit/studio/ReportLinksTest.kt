package io.github.rajvinodh.orbit.studio

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ReportLinksTest {

  @Test
  fun `finds the report link of a passing run`() {
    val line = "Orbit report: file:///w/app/build/orbit-output/orbit-report/index.html\n"
    assertThat(ReportLinks.find(line))
      .isEqualTo("file:///w/app/build/orbit-output/orbit-report/index.html")
    assertThat(ReportLinks.isFailure(line)).isFalse()
  }

  @Test
  fun `finds the report link of a failing run`() {
    val line = "> Orbit: tests failed. See file:///w/app/build/orbit-output/orbit-report/index.html"
    assertThat(ReportLinks.find(line))
      .isEqualTo("file:///w/app/build/orbit-output/orbit-report/index.html")
    assertThat(ReportLinks.isFailure(line)).isTrue()
  }

  @Test
  fun `other output has no report link`() {
    assertThat(ReportLinks.find("> Task :app:assembleDebug")).isNull()
  }
}
