package io.github.rajvinodh.orbit.studio

import com.intellij.execution.ProgramRunnerUtil
import com.intellij.execution.RunManager
import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.RunConfigurationProducer
import com.intellij.execution.executors.DefaultRunExecutor
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.AnAction

/**
 * "Run with Orbit" in the editor and project view menus. Reuses a matching Orbit configuration if
 * there is one, otherwise adds a temporary one, as the built-in Run action does. Not dumb-aware:
 * finding the test needs resolved annotations.
 */
class RunWithOrbitAction : AnAction() {

  override fun getActionUpdateThread() = ActionUpdateThread.BGT

  override fun update(e: AnActionEvent) {
    val context = ConfigurationContext.getFromContext(e.dataContext, e.place)
    val target = OrbitTestTarget.from(context.psiLocation)
    e.presentation.isEnabledAndVisible = target != null
    e.presentation.text =
      when {
        target == null -> "Run with Orbit"
        target.methodName.isNotEmpty() -> "Run '${target.methodName}' with Orbit"
        target.className.isNotEmpty() ->
          "Run '${target.className.substringAfterLast('.')}' with Orbit"
        else -> "Run All Instrumentation Tests with Orbit"
      }
  }

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    val context = ConfigurationContext.getFromContext(e.dataContext, e.place)
    val producer = RunConfigurationProducer.getInstance(OrbitRunConfigurationProducer::class.java)
    val fromContext = producer.findOrCreateConfigurationFromContext(context) ?: return
    val settings = fromContext.configurationSettings
    val runManager = RunManager.getInstance(project)
    if (runManager.findSettings(settings.configuration) == null) {
      runManager.setTemporaryConfiguration(settings)
    }
    runManager.selectedConfiguration = settings
    ProgramRunnerUtil.executeConfiguration(settings, DefaultRunExecutor.getRunExecutorInstance())
  }
}
