package io.github.rajvinodh.orbit.studio

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class OrbitTestTargetTest {

  @Test
  fun `module directory of androidTest sources`() {
    assertThat(OrbitTestTarget.moduleDirOf("/w/app/src/androidTest/java/com/app/LoginTest.kt"))
      .isEqualTo("/w/app")
  }

  @Test
  fun `module directory of KMP and flavor instrumentation sources`() {
    assertThat(OrbitTestTarget.moduleDirOf("/w/shared/src/androidInstrumentedTest/kotlin/A.kt"))
      .isEqualTo("/w/shared")
    assertThat(OrbitTestTarget.moduleDirOf("/w/app/src/androidTestFree/java/A.java"))
      .isEqualTo("/w/app")
  }

  @Test
  fun `the androidTest directory itself`() {
    assertThat(OrbitTestTarget.moduleDirOf("/w/feature/login/src/androidTest/"))
      .isEqualTo("/w/feature/login")
  }

  @Test
  fun `unit test and main sources are not instrumentation tests`() {
    assertThat(OrbitTestTarget.moduleDirOf("/w/app/src/test/java/A.kt")).isNull()
    assertThat(OrbitTestTarget.moduleDirOf("/w/app/src/main/java/A.kt")).isNull()
    assertThat(OrbitTestTarget.moduleDirOf("/w/app/src/androidTest")).isNull()
  }
}
