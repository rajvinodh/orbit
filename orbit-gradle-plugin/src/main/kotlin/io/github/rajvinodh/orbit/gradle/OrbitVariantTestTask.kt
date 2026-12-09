package io.github.rajvinodh.orbit.gradle

import com.android.build.api.variant.BuiltArtifactsLoader
import java.io.File
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity

/**
 * `orbit<Variant>AndroidTest`: [OrbitTestTask] whose APKs come from AGP's APK output directories.
 *
 * The directories are the inputs (that is what makes Gradle assemble both APKs first); the APK file
 * inside each one is picked only when the task runs. Picking it while configuring would read
 * `output-metadata.json` before the APK is built, which fails as soon as the configuration cache
 * has to store the task.
 *
 * References AGP types, so it is only registered when `com.android.application` is applied.
 */
abstract class OrbitVariantTestTask : OrbitTestTask() {

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val testApkDir: DirectoryProperty

  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val targetApkDir: DirectoryProperty

  @get:Internal abstract val testApkLoader: Property<BuiltArtifactsLoader>
  @get:Internal abstract val targetApkLoader: Property<BuiltArtifactsLoader>

  override fun resolveTestApk(): File = apkIn(testApkDir.get(), testApkLoader.get())

  override fun resolveTargetApk(): File = apkIn(targetApkDir.get(), targetApkLoader.get())

  /**
   * The APK inside an AGP APK output directory. With ABI/density splits, the universal (unfiltered)
   * APK is preferred, else the first one.
   */
  private fun apkIn(dir: Directory, loader: BuiltArtifactsLoader): File {
    val artifacts =
      loader.load(dir)
        ?: throw GradleException("Orbit: no APK metadata (output-metadata.json) in ${dir.asFile}")
    val element =
      artifacts.elements.firstOrNull { it.filters.isEmpty() }
        ?: artifacts.elements.firstOrNull()
        ?: throw GradleException("Orbit: no APK found in ${dir.asFile}")
    return File(element.outputFile)
  }
}
