import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
  id("org.jetbrains.kotlin.jvm") version "2.4.0"
  id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "io.github.rajvinodh"

version = providers.gradleProperty("pluginVersion").get()

repositories {
  mavenCentral()
  intellijPlatform { defaultRepositories() }
}

kotlin { jvmToolchain(21) }

dependencies {
  intellijPlatform {
    local(providers.gradleProperty("studioPath"))
    // org.jetbrains.android: the synced build variants (GradleAndroidModel).
    bundledPlugins("com.intellij.java", "org.jetbrains.plugins.gradle", "org.jetbrains.android")
    testFramework(TestFrameworkType.Platform)
  }

  testImplementation("org.junit.jupiter:junit-jupiter:5.10.1")
  testImplementation("org.assertj:assertj-core:3.24.2")
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
  // The platform test framework still links against JUnit 4.
  testRuntimeOnly("junit:junit:4.13.2")
}

intellijPlatform {
  // Forms instrumentation needs javac for the target platform; the plugin has no .form files.
  instrumentCode = false
  pluginConfiguration {
    version = project.version.toString()
    // TextFieldWithBrowseButton.addBrowseFolderListener(Project, FileChooserDescriptor) is 2024.3+.
    ideaVersion { sinceBuild = "243" }
  }
}

tasks.test { useJUnitPlatform() }
