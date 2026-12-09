#!/usr/bin/env bash
# E2E on two AVDs. Runs as the `script` of reactivecircus/android-emulator-runner, which has
# already booted emulator-5554 (API 30, default, x86_64) and installed that system image.
# This starts a second AVD on 5556 from the same image, so DISTRIBUTE work-stealing and
# multi-device FANOUT run against real devices, then runs the destructive disconnect test last
# against the second AVD only (the action owns and shuts down 5554 itself).
set -euo pipefail

SDK="${ANDROID_HOME:-$ANDROID_SDK_ROOT}"
ADB="$SDK/platform-tools/adb"
SERIAL=emulator-5556
IMAGE="system-images;android-30;default;x86_64"
LOG="${RUNNER_TEMP:-/tmp}/$SERIAL.log"

echo "::group::Start second AVD ($SERIAL)"
echo "no" | "$SDK/cmdline-tools/latest/bin/avdmanager" create avd --force -n orbit-second -k "$IMAGE"
"$SDK/emulator/emulator" -avd orbit-second -port 5556 -no-window -no-snapshot -noaudio \
  -no-boot-anim -gpu swiftshader_indirect -camera-back none -memory 2048 >"$LOG" 2>&1 &

"$ADB" -s "$SERIAL" wait-for-device
timeout 600 bash -c "until [ \"\$('$ADB' -s $SERIAL shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')\" = 1 ]; do sleep 5; done" \
  || { echo "::error::$SERIAL did not boot in 10 min"; tail -50 "$LOG"; exit 1; }
for s in window_animation_scale transition_animation_scale animator_duration_scale; do
  "$ADB" -s "$SERIAL" shell settings put global "$s" 0
done
"$ADB" devices
echo "::endgroup::"

status=0

echo "::group::E2E suite (2 devices)"
./gradlew :orbit-runner:e2eTest || status=$?
echo "::endgroup::"

# Destructive: kills $SERIAL mid-test. Last, so nothing else needs that device afterwards.
echo "::group::Disconnect E2E (kills $SERIAL)"
ORBIT_E2E_DISCONNECT=1 ORBIT_E2E_DISCONNECT_SERIAL="$SERIAL" \
  ./gradlew :orbit-runner:e2eTest --tests 'io.github.rajvinodh.orbit.DisconnectE2ETest' || status=$?
echo "::endgroup::"

exit "$status"
