package io.github.rajvinodh.orbit.studio

import com.intellij.psi.PsiDirectory
import com.intellij.psi.PsiElement
import com.intellij.psi.util.ClassUtil
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UFile
import org.jetbrains.uast.UMethod
import org.jetbrains.uast.getUastParentOfType
import org.jetbrains.uast.toUElement

/**
 * What to run for a place in the code: a test method, a test class, or every instrumentation test
 * of a module (an androidTest directory or file without a single test class).
 *
 * Java and Kotlin both go through UAST.
 */
data class OrbitTestTarget(
  val moduleDir: String,
  val className: String = "",
  val methodName: String = "",
) {

  companion object {
    private val JUNIT_TEST = setOf("org.junit.Test", "org.junit.jupiter.api.Test")

    fun from(element: PsiElement?): OrbitTestTarget? {
      element ?: return null
      if (element is PsiDirectory) {
        return moduleDirOf(element.virtualFile.path + "/")?.let { OrbitTestTarget(it) }
      }
      val path = element.containingFile?.virtualFile?.path ?: return null
      val moduleDir = moduleDirOf(path) ?: return null

      val method = element.getUastParentOfType(UMethod::class.java, false)
      val cls =
        (method?.uastParent as? UClass) ?: element.getUastParentOfType(UClass::class.java, false)
      if (method != null && cls != null && isTest(method)) {
        val name = jvmName(cls) ?: return null
        return OrbitTestTarget(moduleDir, name, method.name)
      }
      if (cls != null) {
        return if (hasTests(cls)) jvmName(cls)?.let { OrbitTestTarget(moduleDir, it) } else null
      }
      // Outside any class, e.g. on the package statement: the file's only test class, if one.
      val file = element.containingFile.toUElement() as? UFile ?: return null
      val testClasses = file.classes.filter { hasTests(it) }
      return when (testClasses.size) {
        0 -> null
        1 -> jvmName(testClasses.single())?.let { OrbitTestTarget(moduleDir, it) }
        else -> OrbitTestTarget(moduleDir)
      }
    }

    private val ANDROID_TEST_DIR =
      Regex("""^(.+)/src/(androidTest|androidInstrumentedTest)[^/]*/""")

    /**
     * The Gradle module directory for a path inside its androidTest sources (also KMP's
     * androidInstrumentedTest and flavor-specific `androidTestFree`-style directories).
     */
    fun moduleDirOf(path: String): String? = ANDROID_TEST_DIR.find(path)?.groupValues?.get(1)

    private fun isTest(method: UMethod) = method.uAnnotations.any { it.qualifiedName in JUNIT_TEST }

    private fun hasTests(cls: UClass) =
      !cls.javaPsi.hasModifierProperty("abstract") && cls.methods.any { isTest(it) }

    /** The binary name instrumentation expects, e.g. `com.app.Outer$Inner`. */
    private fun jvmName(cls: UClass): String? = ClassUtil.getJVMClassName(cls.javaPsi)
  }
}
