package io.github.rajvinodh.orbit.studio

import org.assertj.core.api.Assertions.assertThat
import org.jdom.Element
import org.junit.jupiter.api.Test

class OrbitOptionsTest {

  @Test
  fun `default options pass no orbit properties`() {
    assertThat(OrbitOptions().gradleProperties()).isEmpty()
  }

  @Test
  fun `options map onto -Porbit properties`() {
    val o =
      OrbitOptions(
        className = "com.app.LoginTest",
        methodName = "logsIn",
        executionMode = "FANOUT",
        devices = " emulator-5554 , ,emulator-5556 ",
        retries = "2",
        recordVideo = TriState.ON,
        trackLogcat = TriState.OFF,
        instrumentationArgs = "env=qa",
      )

    assertThat(o.gradleProperties())
      .containsExactly(
        "-Porbit.className=com.app.LoginTest",
        "-Porbit.methodName=logsIn",
        "-Porbit.executionMode=FANOUT",
        "-Porbit.devices=emulator-5554,emulator-5556",
        "-Porbit.retries=2",
        "-Porbit.recordVideo=true",
        "-Porbit.trackLogcat=false",
        "-Porbit.instrumentationArgs=env=qa",
      )
  }

  @Test
  fun `problems are reported for an unrunnable configuration`() {
    val o = OrbitOptions(methodName = "logsIn", retries = "-1", executionMode = "ALL")

    assertThat(o.problems())
      .containsExactly(
        "Gradle project is not set",
        "Test method needs a test class",
        "Retries must be a whole number, 0 or more",
        "Execution mode must be one of DISTRIBUTE, FANOUT",
      )
  }

  @Test
  fun `the task defaults to following the selected build variant`() {
    assertThat(OrbitOptions().task).isEmpty()
  }

  @Test
  fun `a complete configuration has no problems`() {
    val o = OrbitOptions(gradleProjectPath = "/p/app", className = "com.A", methodName = "b")
    assertThat(o.problems()).isEmpty()
  }

  @Test
  fun `options survive a write and read`() {
    val o =
      OrbitOptions(
        gradleProjectPath = "/p/app",
        task = "orbitTest",
        className = "com.A",
        methodName = "b",
        executionMode = "DISTRIBUTE",
        devices = "emulator-5554",
        retries = "1",
        recordVideo = TriState.OFF,
        trackLogcat = TriState.ON,
        clearAppData = TriState.ON,
        instrumentationArgs = "a=b",
        extraGradleArgs = "--info",
        openReport = true,
      )
    val parent = Element("configuration")

    o.writeTo(parent)

    assertThat(OrbitOptions.readFrom(parent)).isEqualTo(o)
  }

  @Test
  fun `a configuration saved without orbit options reads as defaults`() {
    assertThat(OrbitOptions.readFrom(Element("configuration"))).isEqualTo(OrbitOptions())
  }
}
