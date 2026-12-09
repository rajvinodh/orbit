package io.github.rajvinodh.orbit.studio

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.RunProfileState
import com.intellij.execution.configurations.RuntimeConfigurationError
import com.intellij.execution.executors.DefaultDebugExecutor
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunConfiguration
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.util.execution.ParametersListUtil
import java.io.File
import org.jdom.Element
import org.jetbrains.plugins.gradle.util.GradleConstants

/**
 * Runs an Orbit Gradle task with the options turned into `-Porbit.*` properties. By default the
 * task is `orbit<Variant>AndroidTest` for the module's selected build variant.
 *
 * Built on the Gradle run machinery so the run shows up in the Run tool window like any Gradle
 * task, with its build output, cancellation and rerun.
 */
class OrbitRunConfiguration(project: Project, factory: ConfigurationFactory, name: String) :
  ExternalSystemRunConfiguration(GradleConstants.SYSTEM_ID, project, factory, name) {

  var options: OrbitOptions = OrbitOptions()
    set(value) {
      field = value
      syncGradleSettings()
    }

  init {
    isDebuggingDisabled = true
    syncGradleSettings()
  }

  /** Mirrors [options] into the Gradle task settings the base class executes and persists. */
  private fun syncGradleSettings() {
    settings.externalSystemIdString = GradleConstants.SYSTEM_ID.id
    settings.externalProjectPath = options.gradleProjectPath
    // Empty until run time when following the selected build variant (see resolveTask).
    settings.taskNames = listOfNotNull(options.task.trim().ifEmpty { null })
    settings.scriptParameters =
      ParametersListUtil.join(
        options.gradleProperties() + ParametersListUtil.parse(options.extraGradleArgs)
      )
  }

  override fun suggestedName(): String {
    val cls = options.className.substringAfterLast('.').substringAfterLast('$')
    return when {
      cls.isEmpty() -> "Orbit: ${File(options.gradleProjectPath).name.ifEmpty { "all tests" }}"
      options.methodName.isNotEmpty() -> "Orbit: $cls.${options.methodName}"
      else -> "Orbit: $cls"
    }
  }

  override fun getConfigurationEditor(): SettingsEditor<ExternalSystemRunConfiguration> =
    OrbitSettingsEditor(project)

  override fun checkConfiguration() {
    options.problems().firstOrNull()?.let { throw RuntimeConfigurationError(it) }
    if (!File(options.gradleProjectPath).isDirectory) {
      throw RuntimeConfigurationError("Gradle project directory does not exist")
    }
    resolveTask()
  }

  /**
   * The task to run: the configured one, else `orbit<Variant>AndroidTest` for the variant currently
   * selected in Build Variants, so switching variants there switches what Orbit runs.
   */
  private fun resolveTask(): String {
    options.task
      .trim()
      .takeIf { it.isNotEmpty() }
      ?.let {
        return it
      }
    return when (
      val r = OrbitTasks.resolve(OrbitTasks.variantsOf(project, options.gradleProjectPath))
    ) {
      is OrbitTasks.Resolution.Task -> r.name
      is OrbitTasks.Resolution.Problem -> throw RuntimeConfigurationError(r.message)
    }
  }

  override fun getState(executor: Executor, env: ExecutionEnvironment): RunProfileState? {
    // Debug would attach to the Gradle daemon, not to the app under test.
    if (executor.id == DefaultDebugExecutor.EXECUTOR_ID) return null
    syncGradleSettings()
    val task =
      try {
        resolveTask()
      } catch (e: RuntimeConfigurationError) {
        throw ExecutionException(e.localizedMessage)
      }
    settings.taskNames = listOf(task)
    return OrbitRunnableState(settings, project, this, env, options.openReport).also {
      copyUserDataTo(it)
    }
  }

  override fun readExternal(element: Element) {
    super.readExternal(element)
    options = OrbitOptions.readFrom(element)
  }

  override fun writeExternal(element: Element) {
    syncGradleSettings()
    super.writeExternal(element)
    options.writeTo(element)
  }

  override fun clone(): ExternalSystemRunConfiguration =
    (super.clone() as OrbitRunConfiguration).also { it.options = options }
}
