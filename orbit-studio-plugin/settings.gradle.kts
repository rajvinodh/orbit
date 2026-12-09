// Standalone build: the IntelliJ Platform needs a newer Kotlin and Gradle than the root build
// (Kotlin 1.9, Gradle 8.9), and the two Kotlin plugins cannot share one build.
rootProject.name = "orbit-studio-plugin"

pluginManagement {
  repositories {
    gradlePluginPortal()
    mavenCentral()
  }
}
