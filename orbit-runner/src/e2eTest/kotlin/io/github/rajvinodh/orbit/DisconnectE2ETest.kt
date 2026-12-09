package io.github.rajvinodh.orbit

import com.android.ddmlib.testrunner.ITestRunListener
import com.android.ddmlib.testrunner.TestIdentifier
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.rajvinodh.orbit.config.RunConfig
import io.github.rajvinodh.orbit.domain.ExecutionMode
import java.io.File
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

/**
 * Real-device disconnection: kills a live emulator (`adb emu kill`) while a test is executing and
 * verifies Orbit detects it, records the in-flight test as FAIL, ignores the rest, and doesn't leak
 * the scrcpy recorder.
 *
 * DESTRUCTIVE — the emulator is gone afterwards. Opt-in only, and run it on its own (JUnit class
 * order is not guaranteed, so running it alongside [E2ETest] can kill the AVD under that test):
 * ```
 * ORBIT_E2E_DISCONNECT=1 ./gradlew :orbit-runner:e2eTest --tests DisconnectE2ETest
 * ```
 *
 * Set `ORBIT_E2E_DISCONNECT_SERIAL=emulator-5556` to choose which emulator dies. CI runs this last,
 * against its second AVD (see .github/scripts/e2e-two-avds.sh).
 *
 * Preconditions: ANDROID_HOME set, test-app APKs built, an emulator (`emulator-XXXX`) online, and
 * scrcpy on PATH.
 */
class DisconnectE2ETest {

  companion object {
    private val outputDir =
      File(System.getProperty("orbit.e2e.outputDir", "build/e2e-output") + "-disconnect")
    private val reportDir = File(outputDir, "orbit-report")

    private val testApkDir = File("../test-app/composeApp/build/outputs/apk/androidTest/debug")
    private val appApkDir = File("../test-app/composeApp/build/outputs/apk/debug")

    // Both of these sleep 10s on-device — long enough to reliably kill the emulator mid-test.
    private const val SLOW_TEST_PREFIX = "mainActivity_displaysContentFromActivityLifecycle"

    private lateinit var serial: String
    private val killedDuring = AtomicReference<String?>(null)
    private val startedBeforeKill = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    @JvmStatic
    @BeforeAll
    fun runOrbitAndKillEmulator() {
      assumeTrue(
        System.getenv("ORBIT_E2E_DISCONNECT") == "1",
        "Skipping: destructive test — set ORBIT_E2E_DISCONNECT=1 to run",
      )
      val androidHome = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
      assumeTrue(androidHome != null, "Skipping: ANDROID_HOME/ANDROID_SDK_ROOT is not set")
      val adb = File(androidHome!!, "platform-tools${File.separator}adb").absolutePath

      // ORBIT_E2E_DISCONNECT_SERIAL picks the victim (CI kills its 2nd AVD, not the one the
      // emulator action owns); otherwise the first online emulator.
      val wanted = System.getenv("ORBIT_E2E_DISCONNECT_SERIAL")?.takeIf { it.isNotBlank() }
      val emulator = onlineEmulators(adb).firstOrNull { wanted == null || it == wanted }
      assumeTrue(
        emulator != null,
        "Skipping: no online emulator ${wanted ?: "(emulator-XXXX)"} found",
      )
      serial = emulator!!

      val testApk = testApkDir.listFiles()?.firstOrNull { it.name.endsWith(".apk") }
      val appApk = appApkDir.listFiles()?.firstOrNull { it.name.endsWith(".apk") }
      assumeTrue(testApk != null && appApk != null, "Skipping: test-app APKs not built")

      // Kill the emulator the first time a slow (10s) test starts on it.
      val fired = AtomicBoolean(false)
      val killer =
        object : ITestRunListener {
          override fun testStarted(test: TestIdentifier) {
            if (!fired.get()) startedBeforeKill.add(test.testName)
            if (test.testName.startsWith(SLOW_TEST_PREFIX) && fired.compareAndSet(false, true)) {
              killedDuring.set(test.testName)
              Thread {
                  Thread.sleep(2_000) // let the test get going on-device
                  ProcessBuilder(adb, "-s", serial, "emu", "kill").start().waitFor()
                }
                .start()
            }
          }

          override fun testRunStarted(runName: String, testCount: Int) {}

          override fun testFailed(test: TestIdentifier, trace: String) {}

          override fun testAssumptionFailure(test: TestIdentifier, trace: String) {}

          override fun testIgnored(test: TestIdentifier) {}

          override fun testEnded(test: TestIdentifier, testMetrics: Map<String, String>) {}

          override fun testRunFailed(errorMessage: String) {}

          override fun testRunStopped(elapsedTime: Long) {}

          override fun testRunEnded(elapsedTime: Long, runMetrics: Map<String, String>) {}
        }

      val config =
        RunConfig.builder()
          .testApk(testApk!!)
          .otherApk(appApk!!)
          .appPackage("io.github.rajvinodh.orbit.testapp")
          .testPackage("io.github.rajvinodh.orbit.testapp.test")
          .testRunner("androidx.test.runner.AndroidJUnitRunner")
          .serial(serial)
          .adbTimeout(Duration.ofSeconds(30))
          .availabilityTimeoutMin(1)
          .output(outputDir)
          .androidSdk(File(androidHome))
          .reportTitle("E2E — emulator killed mid-test")
          .recordVideo(true)
          .executionMode(ExecutionMode.FANOUT)
          .testRunListener(killer)
          .build()

      // A disconnect must not hang the run — the whole thing should finish well inside this.
      assertTimeoutPreemptively(Duration.ofMinutes(5)) { OrbitRunner(config).run() }

      assumeTrue(fired.get(), "Emulator was never killed — no slow test started")
    }

    private fun onlineEmulators(adb: String): List<String> =
      try {
        val p = ProcessBuilder(adb, "devices").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
          .lines()
          .drop(1)
          .map { it.trim().split(Regex("\\s+")) }
          .filter { it.size == 2 && it[1] == "device" && it[0].startsWith("emulator-") }
          .map { it[0] }
      } catch (e: Exception) {
        emptyList()
      }
  }

  @Test
  fun `device is reported as DISCONNECTED`() {
    assertThat(device()["status"].asString).isEqualTo("DISCONNECTED")
    assertThat(device()["disconnectedAt"].isJsonNull).isFalse()
  }

  @Test
  fun `test running when the emulator died is FAIL due to device disconnection`() {
    val inFlight = tests().single { it["methodName"].asString == killedDuring.get() }
    assertThat(inFlight["status"].asString).isEqualTo("FAIL")
    assertThat(inFlight["exception"].asString).containsIgnoringCase("disconnected")
  }

  @Test
  fun `tests that never started are IGNORED due to device disconnection`() {
    val byName = tests().associateBy { it["methodName"].asString }
    // every one of the 4 tests is accounted for — nothing silently lost
    assertThat(byName.keys)
      .containsExactlyInAnyOrder(
        "mainActivity_displaysContentFromActivityLifecycle",
        "mainActivity_displaysContentFromActivityLifecycle_failure",
        "mainActivity_ignoredTest",
        "mainActivity_assumptionFailureTest",
      )
    val neverStarted = byName.keys - startedBeforeKill
    neverStarted.forEach { name ->
      val t = byName.getValue(name)
      assertThat(t["status"].asString).describedAs(name).isEqualTo("IGNORED")
      assertThat(t["ignoredReason"].asString).describedAs(name).containsIgnoringCase("disconnected")
    }
  }

  @Test
  fun `no scrcpy process is left running for the killed emulator`() {
    val leaked =
      ProcessHandle.allProcesses()
        .filter { ph ->
          val cmd = ph.info().commandLine().orElse("")
          cmd.contains("scrcpy") && cmd.contains(serial)
        }
        .toList()
    assertThat(leaked).describedAs("leaked scrcpy processes").isEmpty()
  }

  @Test
  fun `report is still generated`() {
    assertThat(File(reportDir, "index.html")).exists()
    assertThat(File(reportDir, "data.json")).exists()
  }

  // ── helpers ────────────────────────────────────────────────────────────

  private fun device(): JsonObject =
    JsonParser.parseReader(File(reportDir, "data.json").reader())
      .asJsonObject["devices"]
      .asJsonArray
      .map { it.asJsonObject }
      .single { it["serial"].asString == serial }

  private fun tests(): List<JsonObject> = device()["tests"].asJsonArray.map { it.asJsonObject }
}
