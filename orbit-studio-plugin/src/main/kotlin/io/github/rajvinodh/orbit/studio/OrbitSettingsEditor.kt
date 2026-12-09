package io.github.rajvinodh.orbit.studio

import com.intellij.openapi.externalSystem.service.execution.ExternalSystemRunConfiguration
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.ui.TextFieldWithBrowseButton
import com.intellij.ui.DocumentAdapter
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBTextField
import com.intellij.ui.dsl.builder.AlignX
import com.intellij.ui.dsl.builder.panel
import javax.swing.DefaultComboBoxModel
import javax.swing.JComponent
import javax.swing.event.DocumentEvent

/** The Orbit run configuration form. Empty fields leave the project's orbit.gradle in charge. */
class OrbitSettingsEditor(private val project: Project) :
  SettingsEditor<ExternalSystemRunConfiguration>() {

  private val gradleProject =
    TextFieldWithBrowseButton().apply {
      addBrowseFolderListener(
        project,
        FileChooserDescriptorFactory.createSingleFolderDescriptor()
          .withTitle("Gradle Project")
          .withDescription("The module that applies the io.github.rajvinodh.orbit plugin"),
      )
    }
  /** Editable: holds a [TaskChoice] from the list, or a task name the user typed. */
  private val task = ComboBox<Any>().apply { isEditable = true }
  private val className = JBTextField()
  private val methodName = JBTextField()
  private val executionMode = ComboBox(arrayOf(MODE_DEFAULT) + OrbitOptions.EXECUTION_MODES)
  private val devices = JBTextField()
  private val retries = JBTextField(4)
  private val recordVideo = ComboBox(TriState.entries.toTypedArray())
  private val trackLogcat = ComboBox(TriState.entries.toTypedArray())
  private val clearAppData = ComboBox(TriState.entries.toTypedArray())
  private val instrumentationArgs = JBTextField()
  private val extraGradleArgs = JBTextField()
  private val openReport = JBCheckBox("Open the report in the browser when the run ends")

  override fun createEditor(): JComponent = panel {
    group("Gradle") {
      row("Gradle project:") { cell(gradleProject).align(AlignX.FILL) }
      row("Task:") {
        cell(task)
          .align(AlignX.FILL)
          .comment(
            "By default follows the Build Variants tool window. orbit&lt;Variant&gt;AndroidTest " +
              "builds the APKs first; orbitTest runs prebuilt ones"
          )
      }
      row("Gradle arguments:") {
        cell(extraGradleArgs).align(AlignX.FILL).comment("Passed to Gradle as-is, e.g. --info")
      }
    }
    group("Tests") {
      row("Class:") {
        cell(className).align(AlignX.FILL).comment("Fully qualified. Empty runs every test")
      }
      row("Method:") { cell(methodName).align(AlignX.FILL) }
      row("Instrumentation args:") {
        cell(instrumentationArgs).align(AlignX.FILL).comment("key=value, comma-separated")
      }
    }
    group("Devices") {
      row("Serials:") {
        cell(devices)
          .align(AlignX.FILL)
          .comment("Comma-separated, e.g. emulator-5554,emulator-5556. Empty uses orbit.gradle")
      }
      row("Execution mode:") {
        cell(executionMode)
          .comment("DISTRIBUTE shares the tests across devices; FANOUT runs all of them on each")
      }
      row("Retries:") { cell(retries).comment("Reruns of a failing test. Empty uses orbit.gradle") }
    }
    group("Collect") {
      row("Record video:") { cell(recordVideo) }
      row("Logcat:") { cell(trackLogcat) }
      row("Clear app data:") { cell(clearAppData) }
      row { cell(openReport) }
    }
  }

  init {
    // Another module has other variants.
    gradleProject.textField.document.addDocumentListener(
      object : DocumentAdapter() {
        override fun textChanged(e: DocumentEvent) = refreshTaskChoices(selectedTask())
      }
    )
  }

  /** Lists the selected-variant default, every variant with an androidTest, and orbitTest. */
  private fun refreshTaskChoices(current: String) {
    val variants = OrbitTasks.variantsOf(project, gradleProject.text.trim())
    val auto =
      TaskChoice(
        "",
        variants?.let { "Selected build variant (now: ${it.selected})" } ?: "Selected build variant",
      )
    val choices =
      listOf(auto) +
        variants?.testable.orEmpty().map { OrbitTasks.forVariant(it) }.map { TaskChoice(it, it) } +
        TaskChoice(OrbitTasks.PREBUILT, "${OrbitTasks.PREBUILT} (prebuilt APKs)")
    task.model = DefaultComboBoxModel(choices.toTypedArray<Any>())
    task.selectedItem = choices.firstOrNull { it.task == current } ?: current
  }

  private fun selectedTask(): String =
    when (val item = task.editor.item ?: task.selectedItem) {
      is TaskChoice -> item.task
      else ->
        (item?.toString() ?: "").trim().let { typed ->
          // Typing over a listed label (or re-selecting it) maps back to its task.
          (0 until task.itemCount)
            .map { task.getItemAt(it) }
            .filterIsInstance<TaskChoice>()
            .firstOrNull { it.label == typed }
            ?.task ?: typed
        }
    }

  private data class TaskChoice(val task: String, val label: String) {
    override fun toString() = label
  }

  override fun resetEditorFrom(configuration: ExternalSystemRunConfiguration) {
    val o = (configuration as OrbitRunConfiguration).options
    gradleProject.text = o.gradleProjectPath
    refreshTaskChoices(o.task)
    className.text = o.className
    methodName.text = o.methodName
    executionMode.selectedItem = o.executionMode.ifEmpty { MODE_DEFAULT }
    devices.text = o.devices
    retries.text = o.retries
    recordVideo.selectedItem = o.recordVideo
    trackLogcat.selectedItem = o.trackLogcat
    clearAppData.selectedItem = o.clearAppData
    instrumentationArgs.text = o.instrumentationArgs
    extraGradleArgs.text = o.extraGradleArgs
    openReport.isSelected = o.openReport
  }

  override fun applyEditorTo(configuration: ExternalSystemRunConfiguration) {
    (configuration as OrbitRunConfiguration).options =
      OrbitOptions(
        gradleProjectPath = gradleProject.text.trim(),
        task = selectedTask(),
        className = className.text.trim(),
        methodName = methodName.text.trim(),
        executionMode = (executionMode.selectedItem as String).takeIf { it != MODE_DEFAULT } ?: "",
        devices = devices.text.trim(),
        retries = retries.text.trim(),
        recordVideo = recordVideo.selectedItem as TriState,
        trackLogcat = trackLogcat.selectedItem as TriState,
        clearAppData = clearAppData.selectedItem as TriState,
        instrumentationArgs = instrumentationArgs.text.trim(),
        extraGradleArgs = extraGradleArgs.text.trim(),
        openReport = openReport.isSelected,
      )
  }

  private companion object {
    const val MODE_DEFAULT = "From orbit.gradle"
  }
}
