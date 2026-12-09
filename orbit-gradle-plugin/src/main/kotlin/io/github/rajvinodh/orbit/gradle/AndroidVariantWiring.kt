package io.github.rajvinodh.orbit.gradle

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration

/**
 * Registers `orbit<Variant>AndroidTest` for every application variant that has an androidTest
 * component, e.g. `orbitDebugAndroidTest`, `orbitFreeDebugAndroidTest`.
 *
 * The APKs come from AGP's public artifacts API (`SingleArtifact.APK`). Wiring those directories into
 * the task's inputs is what makes Gradle build (assemble) both APKs before Orbit runs; the APK file
 * in each is picked at execution time (see [OrbitVariantTestTask]). The packages
 * and runner come from the variant, so nothing has to be configured by hand.
 *
 * Only loaded when `com.android.application` is applied: AGP is compileOnly.
 */
internal object AndroidVariantWiring {

  fun register(
    project: Project,
    ext: OrbitExtension,
    overrides: GradleOverrides,
    runnerClasspath: Configuration,
  ) {
    val components = project.extensions.getByType(ApplicationAndroidComponentsExtension::class.java)
    val sdkDirectory = components.sdkComponents.sdkDirectory

    components.onVariants { variant ->
      val androidTest = variant.androidTest ?: return@onVariants

      val taskName = "orbit" + androidTest.name.replaceFirstChar { it.uppercaseChar() }
      project.tasks.register(taskName, OrbitVariantTestTask::class.java) {
        description = "Builds ${variant.name} + its androidTest APK, then runs them with Orbit."
        OrbitPlugin.configureCommon(this, ext, overrides, runnerClasspath)

        targetApkDir.set(variant.artifacts.get(SingleArtifact.APK))
        targetApkLoader.set(variant.artifacts.getBuiltArtifactsLoader())
        testApkDir.set(androidTest.artifacts.get(SingleArtifact.APK))
        testApkLoader.set(androidTest.artifacts.getBuiltArtifactsLoader())
        appPackage.set(variant.applicationId)
        testPackage.set(androidTest.applicationId)
        testRunner.set(androidTest.instrumentationRunner)
        sdkDir.set(overrides.directory("sdkDir").orElse(ext.sdkDir).orElse(sdkDirectory))
      }
    }
  }
}

