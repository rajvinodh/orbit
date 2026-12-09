package io.github.rajvinodh.orbit.studio

import io.github.rajvinodh.orbit.studio.OrbitTasks.Resolution
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class OrbitTasksTest {

  @Test
  fun `task name of a variant matches the Gradle plugin's`() {
    assertThat(OrbitTasks.forVariant("debug")).isEqualTo("orbitDebugAndroidTest")
    assertThat(OrbitTasks.forVariant("freeStaging")).isEqualTo("orbitFreeStagingAndroidTest")
  }

  @Test
  fun `selected variant with androidTest gives its task`() {
    val variants = ModuleVariants("paidDebug", listOf("freeDebug", "paidDebug"))
    assertThat(OrbitTasks.resolve(variants)).isEqualTo(Resolution.Task("orbitPaidDebugAndroidTest"))
  }

  @Test
  fun `selected variant without androidTest names the ones that have it`() {
    val variants = ModuleVariants("freeRelease", listOf("freeDebug", "paidDebug"))

    val r = OrbitTasks.resolve(variants)

    assertThat(r).isInstanceOf(Resolution.Problem::class.java)
    assertThat((r as Resolution.Problem).message)
      .contains("'freeRelease'")
      .contains("'freeDebug' or 'paidDebug'")
  }

  @Test
  fun `module without instrumentation tests`() {
    val r = OrbitTasks.resolve(ModuleVariants("debug", emptyList()))
    assertThat((r as Resolution.Problem).message).contains("No build variant")
  }

  @Test
  fun `unsynced or non-Android module asks to sync or choose a task`() {
    val r = OrbitTasks.resolve(null)
    assertThat((r as Resolution.Problem).message)
      .contains("Sync the project")
      .contains("choose a task")
  }
}
