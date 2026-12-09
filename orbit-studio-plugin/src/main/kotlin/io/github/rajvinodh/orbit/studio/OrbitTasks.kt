package io.github.rajvinodh.orbit.studio

import com.android.tools.idea.gradle.project.model.GradleAndroidModel
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.externalSystem.util.ExternalSystemApiUtil
import com.intellij.openapi.module.ModuleManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.io.FileUtil

/**
 * The build variants of an Android module as Android Studio last synced them.
 *
 * @param selected the variant picked in the Build Variants tool window
 * @param testable the variants that have an androidTest APK (those of the `testBuildType`), which
 *   are the ones the Orbit Gradle plugin registers `orbit<Variant>AndroidTest` for
 */
data class ModuleVariants(val selected: String, val testable: List<String>)

/** Which Orbit Gradle task a run uses when the configuration leaves the task empty. */
object OrbitTasks {

  const val PREBUILT = "orbitTest"

  fun forVariant(variant: String) =
    "orbit${variant.replaceFirstChar { it.uppercaseChar() }}AndroidTest"

  sealed interface Resolution {
    data class Task(val name: String) : Resolution

    data class Problem(val message: String) : Resolution
  }

  /** The task for the module's selected build variant, or why there is none. */
  fun resolve(variants: ModuleVariants?): Resolution =
    when {
      variants == null ->
        Resolution.Problem(
          "Can't read the module's build variants. Sync the project with Gradle files, or choose a task."
        )
      variants.selected in variants.testable -> Resolution.Task(forVariant(variants.selected))
      variants.testable.isEmpty() ->
        Resolution.Problem(
          "No build variant of this module has instrumentation tests (androidTest)."
        )
      else ->
        Resolution.Problem(
          "The selected build variant '${variants.selected}' has no androidTest APK. Select " +
            variants.testable.joinToString(" or ") { "'$it'" } +
            " in Build Variants, or choose a task."
        )
    }

  /**
   * Reads the variants of the module at [moduleDir] from Android Studio's Gradle model. Null when
   * that is not an Android module, the project is not synced, or this Studio's model API differs
   * (it is not a stable API, so any linkage error degrades to "choose a task").
   */
  fun variantsOf(project: Project, moduleDir: String): ModuleVariants? =
    try {
      ModuleManager.getInstance(project)
        .modules
        .asSequence()
        .filter { module ->
          ExternalSystemApiUtil.getExternalProjectPath(module)?.let {
            FileUtil.pathsEqual(it, moduleDir)
          } == true
        }
        .firstNotNullOfOrNull { GradleAndroidModel.get(it) }
        ?.let { model ->
          ModuleVariants(
            selected = model.selectedVariantName,
            testable =
              model.androidProject.basicVariants
                .filter { it.testApplicationId != null && !it.hideInStudio }
                .map { it.name }
                .sorted(),
          )
        }
    } catch (e: LinkageError) {
      logger<OrbitTasks>().warn("Android Studio's Gradle model API is not the expected one", e)
      null
    }
}
