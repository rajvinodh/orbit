package io.github.rajvinodh.orbit.studio

import com.intellij.execution.actions.ConfigurationContext
import com.intellij.execution.actions.LazyRunConfigurationProducer
import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiElement

/**
 * Creates Orbit run configurations from the editor and project view: a test method, a test class,
 * or an androidTest directory (every test of the module).
 */
class OrbitRunConfigurationProducer : LazyRunConfigurationProducer<OrbitRunConfiguration>() {

  override fun getConfigurationFactory(): ConfigurationFactory =
    OrbitRunConfigurationType.getInstance().factory

  override fun setupConfigurationFromContext(
    configuration: OrbitRunConfiguration,
    context: ConfigurationContext,
    sourceElement: Ref<PsiElement>,
  ): Boolean {
    val target = OrbitTestTarget.from(context.psiLocation) ?: return false
    // Starts from the Orbit template, so defaults set there (mode, devices, ...) carry over.
    configuration.options =
      configuration.options.copy(
        gradleProjectPath = target.moduleDir,
        className = target.className,
        methodName = target.methodName,
      )
    configuration.name = configuration.suggestedName()
    return true
  }

  override fun isConfigurationFromContext(
    configuration: OrbitRunConfiguration,
    context: ConfigurationContext,
  ): Boolean {
    val target = OrbitTestTarget.from(context.psiLocation) ?: return false
    val o = configuration.options
    return o.gradleProjectPath == target.moduleDir &&
      o.className == target.className &&
      o.methodName == target.methodName
  }
}
