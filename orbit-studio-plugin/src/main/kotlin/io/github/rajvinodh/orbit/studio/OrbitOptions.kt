package io.github.rajvinodh.orbit.studio

import org.jdom.Element

/** A boolean that can also defer to the project's orbit.gradle. */
enum class TriState(val label: String) {
  DEFAULT("From orbit.gradle"),
  ON("On"),
  OFF("Off");

  override fun toString() = label
}

/**
 * What an Orbit run configuration stores. Immutable so that run configuration clones never share
 * state.
 *
 * Every option maps onto a `-Porbit.<name>` Gradle property of the Orbit Gradle plugin, so an empty
 * or [TriState.DEFAULT] value leaves the project's orbit.gradle in charge.
 */
data class OrbitOptions(
  /** Directory of the Gradle (sub)project that applies the Orbit plugin. */
  val gradleProjectPath: String = "",
  /**
   * Empty: `orbit<Variant>AndroidTest` for the variant selected in Build Variants, resolved at run
   * time. Otherwise a task as-is, e.g. `orbitFreeDebugAndroidTest` or `orbitTest` (prebuilt APKs).
   */
  val task: String = "",
  val className: String = "",
  val methodName: String = "",
  /** Empty, `DISTRIBUTE` or `FANOUT`. */
  val executionMode: String = "",
  /** Comma-separated serials. */
  val devices: String = "",
  /** Empty, or a number of retries for failing tests. */
  val retries: String = "",
  val recordVideo: TriState = TriState.DEFAULT,
  val trackLogcat: TriState = TriState.DEFAULT,
  val clearAppData: TriState = TriState.DEFAULT,
  /** `key=value` pairs, comma-separated, merged on top of orbit.gradle's. */
  val instrumentationArgs: String = "",
  /** Passed to Gradle as-is, e.g. `--info -Porbit.title=Nightly`. */
  val extraGradleArgs: String = "",
  val openReport: Boolean = false,
) {

  /** The `-Porbit.*` properties for this run, in a stable order. */
  fun gradleProperties(): List<String> = buildList {
    fun prop(name: String, value: String) {
      if (value.isNotBlank()) add("-Porbit.$name=${value.trim()}")
    }
    fun prop(name: String, value: TriState) {
      when (value) {
        TriState.DEFAULT -> Unit
        TriState.ON -> add("-Porbit.$name=true")
        TriState.OFF -> add("-Porbit.$name=false")
      }
    }
    prop("className", className)
    prop("methodName", methodName)
    prop("executionMode", executionMode)
    prop(
      "devices",
      devices.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(","),
    )
    prop("retries", retries)
    prop("recordVideo", recordVideo)
    prop("trackLogcat", trackLogcat)
    prop("clearAppData", clearAppData)
    prop("instrumentationArgs", instrumentationArgs)
  }

  /** Human-readable problems, empty when the options can run. */
  fun problems(): List<String> = buildList {
    if (gradleProjectPath.isBlank()) add("Gradle project is not set")
    if (methodName.isNotBlank() && className.isBlank()) add("Test method needs a test class")
    if (retries.isNotBlank() && (retries.trim().toIntOrNull() ?: -1) < 0) {
      add("Retries must be a whole number, 0 or more")
    }
    if (executionMode.isNotBlank() && executionMode !in EXECUTION_MODES) {
      add("Execution mode must be one of ${EXECUTION_MODES.joinToString()}")
    }
  }

  fun writeTo(parent: Element) {
    val e = Element(ELEMENT)
    fun attr(name: String, value: String) {
      if (value.isNotEmpty()) e.setAttribute(name, value)
    }
    attr("gradleProjectPath", gradleProjectPath)
    attr("task", task)
    attr("className", className)
    attr("methodName", methodName)
    attr("executionMode", executionMode)
    attr("devices", devices)
    attr("retries", retries)
    attr("recordVideo", recordVideo.name)
    attr("trackLogcat", trackLogcat.name)
    attr("clearAppData", clearAppData.name)
    attr("instrumentationArgs", instrumentationArgs)
    attr("extraGradleArgs", extraGradleArgs)
    attr("openReport", openReport.toString())
    parent.addContent(e)
  }

  companion object {
    const val ELEMENT = "orbit"
    val EXECUTION_MODES = listOf("DISTRIBUTE", "FANOUT")

    fun readFrom(parent: Element): OrbitOptions {
      val e = parent.getChild(ELEMENT) ?: return OrbitOptions()
      fun attr(name: String) = e.getAttributeValue(name) ?: ""
      fun tri(name: String) =
        TriState.entries.firstOrNull { it.name == e.getAttributeValue(name) } ?: TriState.DEFAULT
      return OrbitOptions(
        gradleProjectPath = attr("gradleProjectPath"),
        task = attr("task"),
        className = attr("className"),
        methodName = attr("methodName"),
        executionMode = attr("executionMode"),
        devices = attr("devices"),
        retries = attr("retries"),
        recordVideo = tri("recordVideo"),
        trackLogcat = tri("trackLogcat"),
        clearAppData = tri("clearAppData"),
        instrumentationArgs = attr("instrumentationArgs"),
        extraGradleArgs = attr("extraGradleArgs"),
        openReport = attr("openReport") == "true",
      )
    }
  }
}
