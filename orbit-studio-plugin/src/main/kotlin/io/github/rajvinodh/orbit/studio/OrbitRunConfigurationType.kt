package io.github.rajvinodh.orbit.studio

import com.intellij.execution.configurations.ConfigurationFactory
import com.intellij.execution.configurations.ConfigurationTypeBase
import com.intellij.execution.configurations.ConfigurationTypeUtil
import com.intellij.execution.configurations.RunConfiguration
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.util.NotNullLazyValue

object OrbitIcons {
  @JvmField val Orbit = IconLoader.getIcon("/icons/orbit.svg", OrbitIcons::class.java)
}

class OrbitRunConfigurationType :
  ConfigurationTypeBase(
    ID,
    "Orbit",
    "Run Android instrumentation tests on several devices with Orbit",
    NotNullLazyValue.createValue { OrbitIcons.Orbit },
  ) {

  init {
    addFactory(Factory(this))
  }

  val factory: ConfigurationFactory
    get() = configurationFactories.single()

  private class Factory(type: OrbitRunConfigurationType) : ConfigurationFactory(type) {
    override fun getId() = ID

    override fun createTemplateConfiguration(project: Project): RunConfiguration =
      OrbitRunConfiguration(project, this, "Orbit")
  }

  companion object {
    const val ID = "OrbitRunConfiguration"

    fun getInstance(): OrbitRunConfigurationType =
      ConfigurationTypeUtil.findConfigurationType(OrbitRunConfigurationType::class.java)
  }
}
