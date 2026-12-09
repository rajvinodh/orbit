package io.github.rajvinodh.orbit.studio

import com.intellij.execution.ExecutionResult
import com.intellij.execution.Executor
import com.intellij.execution.process.ProcessEvent
import com.intellij.execution.process.ProcessListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.execution.runners.ProgramRunner
import com.intellij.ide.BrowserUtil
import com.intellij.notification.NotificationAction
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.externalSystem.model.execution.ExternalSystemTaskExecutionSettings
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunConfiguration
import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunnableState
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key

/** The Gradle run, plus a notification linking the Orbit report once the task ends. */
class OrbitRunnableState(
  settings: ExternalSystemTaskExecutionSettings,
  private val project: Project,
  configuration: ExternalSystemRunConfiguration,
  env: ExecutionEnvironment,
  private val openReport: Boolean,
) : ExternalSystemRunnableState(settings, project, false, configuration, env) {

  override fun execute(executor: Executor, runner: ProgramRunner<*>): ExecutionResult? {
    val result = super.execute(executor, runner)
    result?.processHandler?.addProcessListener(ReportListener())
    return result
  }

  /** Picks the report URL out of the task output (see OrbitTestTask in orbit-gradle-plugin). */
  private inner class ReportListener : ProcessListener {
    @Volatile private var reportUrl: String? = null
    @Volatile private var failed = false

    override fun onTextAvailable(event: ProcessEvent, outputType: Key<*>) {
      val text = event.text ?: return
      ReportLinks.find(text)?.let { reportUrl = it }
      if (ReportLinks.isFailure(text)) failed = true
    }

    override fun processTerminated(event: ProcessEvent) {
      val url = reportUrl ?: return
      if (openReport) BrowserUtil.browse(url)
      val failedRun = failed || event.exitCode != 0
      NotificationGroupManager.getInstance()
        .getNotificationGroup(NOTIFICATION_GROUP)
        .createNotification(
          if (failedRun) "Orbit: tests failed" else "Orbit: tests passed",
          "The Orbit report is ready.",
          if (failedRun) NotificationType.WARNING else NotificationType.INFORMATION,
        )
        .addAction(
          NotificationAction.createSimpleExpiring("Open report") { BrowserUtil.browse(url) }
        )
        .notify(project)
    }
  }

  companion object {
    const val NOTIFICATION_GROUP = "Orbit"
  }
}

/** Parsing of the lines OrbitTestTask logs at the end of a run. */
object ReportLinks {
  private val REPORT_URL = Regex("""file:/\S*?orbit-report/index\.html""")

  /** The report URL in [text], if it has one. */
  fun find(text: String): String? = REPORT_URL.find(text)?.value

  /** OrbitTestTask's message when tests failed: "Orbit: tests failed. See file:///…". */
  fun isFailure(text: String): Boolean = text.contains("Orbit: tests failed")
}
