package io.github.rajvinodh.orbit

import com.android.ddmlib.AndroidDebugBridge
import com.android.ddmlib.IDevice
import com.android.ddmlib.testrunner.ITestRunListener
import com.android.ddmlib.testrunner.RemoteAndroidTestRunner
import com.android.ddmlib.testrunner.TestIdentifier
import com.google.gson.JsonParser
import io.github.rajvinodh.orbit.config.RunConfig
import io.github.rajvinodh.orbit.device.DeviceProvisioner
import io.github.rajvinodh.orbit.device.ProvisionResult
import io.github.rajvinodh.orbit.discovery.TestDiscovery
import io.github.rajvinodh.orbit.domain.*
import io.github.rajvinodh.orbit.orchestration.MultiDeviceOrchestrator
import io.mockk.*
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * End-to-end integration tests for the full 5-phase pipeline.
 *
 * Real orchestration and session logic runs; only the DDMLib boundary (TestDiscovery and
 * RemoteAndroidTestRunner) is intercepted so no physical device is required.
 */
class PipelineIntegrationTest {

  @TempDir lateinit var outputDir: File

  private val adb = mockk<AndroidDebugBridge>(relaxed = true)
  private val device1 = mockk<IDevice>(relaxed = true)
  private val device2 = mockk<IDevice>(relaxed = true)
  private val provisioner = mockk<DeviceProvisioner>()

  private val serial1 = "emulator-5554"
  private val serial2 = "emulator-5556"

  private val testA = TestCase("com.example.LoginTest", "testLogin")
  private val testB = TestCase("com.example.LoginTest", "testLogout")
  private val testC = TestCase("com.example.ProfileTest", "testEdit")

  @BeforeEach
  fun setUp() {
    every { device1.serialNumber } returns serial1
    every { device2.serialNumber } returns serial2
    every { device1.state } returns IDevice.DeviceState.ONLINE
    every { device2.state } returns IDevice.DeviceState.ONLINE
    every { device1.isOnline } returns true
    every { device2.isOnline } returns true
    every { adb.devices } returns arrayOf(device1, device2)
    every { provisioner.provision(any(), any()) } returns ProvisionResult.SUCCESS

    mockkConstructor(TestDiscovery::class)
    mockkConstructor(RemoteAndroidTestRunner::class)
  }

  @AfterEach
  fun tearDown() {
    unmockkConstructor(TestDiscovery::class)
    unmockkConstructor(RemoteAndroidTestRunner::class)
  }

  // ─────────────────────────────────────────────────────────────────────

  @Test
  fun `single device — two passing tests appear in summary`() {
    stubDiscovery(testA, testB)
    runnerAlwaysPasses()

    val summary = run(serial1)

    assertThat(summary.results).hasSize(1)
    assertThat(totalResults(summary)).isEqualTo(2)
    assertThat(summary.results[serial1]!!.testResults.values.map { it.status })
      .containsOnly(TestStatus.PASS)
  }

  @Test
  fun `failing test is captured with FAIL status and exception`() {
    stubDiscovery(testA)
    runnerAlwaysFails("java.lang.AssertionError: expected true was false")

    val summary = run(serial1)

    val result = summary.results[serial1]!!.testResults[testA]!!
    assertThat(result.status).isEqualTo(TestStatus.FAIL)
    assertThat(result.exception).contains("AssertionError")
  }

  @Test
  fun `two devices — all three tests executed across both`() {
    stubDiscovery(testA, testB, testC)
    runnerAlwaysPasses()

    val summary = run(serial1, serial2)

    assertThat(summary.results).hasSize(2)
    assertThat(totalResults(summary)).isEqualTo(3)
  }

  @Test
  fun `tests remaining in queue after all provisioning fails land in missed`() {
    stubDiscovery(testA, testB)
    // First call is Phase 1 discovery provisioning (must succeed so discovery can run);
    // every subsequent call is Phase 2 device provisioning, which fails for all devices.
    every { provisioner.provision(any(), any()) } returnsMany
      listOf(ProvisionResult.SUCCESS, ProvisionResult.PROVISIONING_FAILED)

    val summary = run(serial1)

    assertThat(summary.missedTests).containsExactlyInAnyOrder(testA, testB)
    assertThat(totalResults(summary)).isEqualTo(0)
  }

  @Test
  fun `report files are written and data json contains expected fields`() {
    stubDiscovery(testA, testB)
    runnerAlwaysPasses()

    run(config(serial1).toBuilder().reportTitle("Integration Suite").build())

    val reportDir = File(outputDir, "orbit-report")
    assertThat(File(reportDir, "index.html")).exists()
    assertThat(File(reportDir, "data.json")).exists()

    val json = File(reportDir, "data.json").readText()
    assertThat(json).contains("Integration Suite")
    assertThat(json).contains("\"passed\"")
    assertThat(json).contains("\"devices\"")
  }

  @Test
  fun `mixed results — first test fails second passes`() {
    stubDiscovery(testA, testB)

    val callCount = AtomicInteger(0)
    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } answers
      {
        val n = callCount.incrementAndGet()
        val listeners = firstArg<Collection<ITestRunListener>>()
        val id = TestIdentifier("com.example.Test", "t")
        listeners.forEach { it.testRunStarted("run", 1) }
        listeners.forEach { it.testStarted(id) }
        if (n == 1) listeners.forEach { it.testFailed(id, "assertion error on attempt 1") }
        listeners.forEach { it.testEnded(id, emptyMap()) }
        listeners.forEach { it.testRunEnded(100, emptyMap()) }
      }

    val summary = run(serial1)

    val statuses = summary.results[serial1]!!.testResults.values.map { it.status }
    assertThat(statuses).containsExactlyInAnyOrder(TestStatus.FAIL, TestStatus.PASS)
  }

  @Test
  fun `device disconnect mid-run — session marked disconnected in result`() {
    stubDiscovery(testA, testB)

    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } throws RuntimeException("device offline: emulator-5554")

    val summary = run(serial1)

    assertThat(summary.results[serial1]!!.status).isEqualTo(DeviceStatus.DISCONNECTED)
  }

  @Test
  fun `disconnect reported via testRunFailed (no exception) is detected from device state`() {
    stubDiscovery(testA, testB)

    // Real ddmlib behaviour: when the device drops, run() usually does NOT throw — it reports
    // testRunFailed to the listeners. The only reliable signal is the device's ADB state.
    val offline = AtomicBoolean(false)
    every { device1.state } answers
      {
        if (offline.get()) IDevice.DeviceState.OFFLINE else IDevice.DeviceState.ONLINE
      }
    every { device1.isOnline } answers { !offline.get() }
    every { adb.devices } answers
      {
        if (offline.get()) arrayOf(device2) else arrayOf(device1, device2)
      }

    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } answers
      {
        val listeners = firstArg<Collection<ITestRunListener>>()
        val id = TestIdentifier("com.example.Test", "t")
        listeners.forEach { it.testRunStarted("run", 1) }
        listeners.forEach { it.testStarted(id) }
        offline.set(true)
        listeners.forEach {
          it.testRunFailed("Failed to receive adb shell test output within 30000 ms")
        }
        listeners.forEach { it.testRunEnded(0, emptyMap()) }
      }

    val summary = run(serial1)

    val deviceResult = summary.results[serial1]!!
    assertThat(deviceResult.status).isEqualTo(DeviceStatus.DISCONNECTED)
    val inFlight = deviceResult.testResults[testA]!!
    assertThat(inFlight.status).isEqualTo(TestStatus.FAIL)
    assertThat(inFlight.exception).containsIgnoringCase("disconnected")
    // the worker must stop — testB is never attempted on the dead device
    verify(exactly = 1) {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    }
  }

  @Test
  fun `distribute — in-flight test on disconnected device is FAIL, rest run on healthy device`() {
    stubDiscovery(testA, testB, testC)

    // Whichever device makes the first run() call goes offline; every later call passes.
    val calls = AtomicInteger(0)
    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } answers
      {
        if (calls.incrementAndGet() == 1) throw RuntimeException("device offline")
        val listeners = firstArg<Collection<ITestRunListener>>()
        val id = TestIdentifier("com.example.Test", "t")
        listeners.forEach { it.testRunStarted("run", 1) }
        listeners.forEach { it.testStarted(id) }
        listeners.forEach { it.testEnded(id, emptyMap()) }
        listeners.forEach { it.testRunEnded(100, emptyMap()) }
      }

    val summary =
      run(config(serial1, serial2).toBuilder().executionMode(ExecutionMode.DISTRIBUTE).build())

    // Every test accounted for exactly once — nothing lost, nothing duplicated
    val allTests = summary.results.values.flatMap { it.testResults.keys }
    assertThat(allTests).containsExactlyInAnyOrder(testA, testB, testC)
    assertThat(summary.missedTests).isEmpty()

    val disconnected = summary.results.values.filter { it.status == DeviceStatus.DISCONNECTED }
    assertThat(disconnected).hasSize(1)
    val inFlight = disconnected.single().testResults.values.single()
    assertThat(inFlight.status).isEqualTo(TestStatus.FAIL)
    assertThat(inFlight.exception).containsIgnoringCase("disconnected")

    val healthy = summary.results.values.single { it.status != DeviceStatus.DISCONNECTED }
    assertThat(healthy.testResults.values.map { it.status }).containsOnly(TestStatus.PASS)
    assertThat(healthy.testResults).hasSize(2)
  }

  // ── retries ────────────────────────────────────────────────────────────

  /** Each run() call reports the next outcome from [failures]: true = FAIL, false = PASS. */
  private fun runnerOutcomes(vararg failures: Boolean): AtomicInteger {
    val calls = AtomicInteger(0)
    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } answers
      {
        val fail = failures.getOrElse(calls.getAndIncrement()) { false }
        val listeners = firstArg<Collection<ITestRunListener>>()
        val id = TestIdentifier("com.example.Test", "t")
        listeners.forEach { it.testRunStarted("run", 1) }
        listeners.forEach { it.testStarted(id) }
        if (fail) listeners.forEach { it.testFailed(id, "java.lang.AssertionError: flaked") }
        listeners.forEach { it.testEnded(id, emptyMap()) }
        listeners.forEach { it.testRunEnded(100, emptyMap()) }
      }
    return calls
  }

  @Test
  fun `retries — test that fails then passes is PASS, flaky, with the failure kept`() {
    stubDiscovery(testA)
    val calls = runnerOutcomes(true, false)

    val summary = run(config(serial1).toBuilder().retries(2).build())

    val result = summary.results[serial1]!!.testResults[testA]!!
    assertThat(result.status).isEqualTo(TestStatus.PASS)
    assertThat(result.isFlaky).isTrue()
    assertThat(result.attempts).isEqualTo(2)
    assertThat(result.previousAttempts.single().exception).contains("flaked")
    assertThat(calls.get()).isEqualTo(2) // stopped as soon as it passed

    val s =
      JsonParser.parseString(File(outputDir, "orbit-report/data.json").readText())
        .asJsonObject["summary"]
        .asJsonObject
    assertThat(s["passed"].asInt).isEqualTo(1)
    assertThat(s["flaky"].asInt).isEqualTo(1)
  }

  @Test
  fun `retries — test that always fails is retried N times then FAIL`() {
    stubDiscovery(testA)
    val calls = runnerOutcomes(true, true, true, true)

    val summary = run(config(serial1).toBuilder().retries(2).build())

    val result = summary.results[serial1]!!.testResults[testA]!!
    assertThat(result.status).isEqualTo(TestStatus.FAIL)
    assertThat(result.isFlaky).isFalse()
    assertThat(result.attempts).isEqualTo(3)
    assertThat(calls.get()).isEqualTo(3)
  }

  @Test
  fun `retries default to 0 — a failing test runs once`() {
    stubDiscovery(testA)
    val calls = runnerOutcomes(true, false)

    val result = run(serial1).results[serial1]!!.testResults[testA]!!

    assertThat(result.status).isEqualTo(TestStatus.FAIL)
    assertThat(result.attempts).isEqualTo(1)
    assertThat(calls.get()).isEqualTo(1)
  }

  // ── helpers ────────────────────────────────────────────────────────────

  private fun run(vararg serials: String) = run(config(*serials))

  private fun run(cfg: RunConfig) = MultiDeviceOrchestrator(cfg, provisioner).run(adb)

  private fun config(vararg serials: String) =
    RunConfig.builder()
      .testApk(File(outputDir, "test.apk"))
      .appPackage("com.example")
      .apply { serials.forEach { serial(it) } }
      .output(outputDir)
      .build()

  private fun stubDiscovery(vararg tests: TestCase) {
    val builder = DiscoveryResult.builder().activeTests(tests.toList())
    tests.forEach { builder.metadataEntry(it, TestMetadata.builder().testCase(it).build()) }
    every { anyConstructed<TestDiscovery>().run(any()) } returns builder.build()
  }

  private fun runnerAlwaysPasses() {
    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } answers
      {
        val listeners = firstArg<Collection<ITestRunListener>>()
        val id = TestIdentifier("com.example.Test", "t")
        listeners.forEach { it.testRunStarted("run", 1) }
        listeners.forEach { it.testStarted(id) }
        listeners.forEach { it.testEnded(id, emptyMap()) }
        listeners.forEach { it.testRunEnded(100, emptyMap()) }
      }
  }

  private fun runnerAlwaysFails(trace: String) {
    every {
      anyConstructed<RemoteAndroidTestRunner>().run(any<Collection<ITestRunListener>>())
    } answers
      {
        val listeners = firstArg<Collection<ITestRunListener>>()
        val id = TestIdentifier("com.example.Test", "t")
        listeners.forEach { it.testRunStarted("run", 1) }
        listeners.forEach { it.testStarted(id) }
        listeners.forEach { it.testFailed(id, trace) }
        listeners.forEach { it.testEnded(id, emptyMap()) }
        listeners.forEach { it.testRunEnded(100, emptyMap()) }
      }
  }

  private fun totalResults(summary: OrbitSummary) =
    summary.results.values.sumOf { it.testResults.size }
}
