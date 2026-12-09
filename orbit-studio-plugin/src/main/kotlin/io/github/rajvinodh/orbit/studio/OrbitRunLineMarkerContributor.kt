package io.github.rajvinodh.orbit.studio

import com.intellij.execution.lineMarker.RunLineMarkerContributor
import com.intellij.icons.AllIcons
import com.intellij.openapi.actionSystem.ActionManager
import com.intellij.psi.PsiElement
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UMethod
import org.jetbrains.uast.getUParentForIdentifier

/**
 * Puts "Run with Orbit" in the gutter ▶ menu of test classes and test methods under androidTest.
 * The IDE merges every contributor's actions for an element into one ▶ icon, so this adds an entry
 * next to the Android test runner's Run / Debug rather than a second icon.
 */
class OrbitRunLineMarkerContributor : RunLineMarkerContributor() {

  override fun getInfo(element: PsiElement): Info? {
    // Called for every leaf in the file: rule out non-androidTest files before touching UAST.
    val path = element.containingFile?.virtualFile?.path ?: return null
    OrbitTestTarget.moduleDirOf(path) ?: return null

    // Only the name identifier of a class or method gets a marker.
    val owner = getUParentForIdentifier(element) ?: return null
    if (owner !is UClass && owner !is UMethod) return null

    val target = OrbitTestTarget.from(element) ?: return null
    // On a method that is not a test, from() falls back to its class: no marker there.
    if (owner is UMethod && target.methodName.isEmpty()) return null
    if (owner is UClass && target.className.isEmpty()) return null

    val action = ActionManager.getInstance().getAction(ACTION_ID) ?: return null
    return Info(AllIcons.RunConfigurations.TestState.Run, { "Run with Orbit" }, action)
  }

  private companion object {
    const val ACTION_ID = "Orbit.RunWithOrbit"
  }
}
