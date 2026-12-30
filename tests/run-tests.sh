#!/bin/sh
# SPDX-License-Identifier: GPL-3.0-only
# Runs PadRemote's desktop tests: pure-Java core tests + Python PC server tests.
set -eu

ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT"
JAVAC=${JAVAC:-javac}
JAVA=${JAVA:-java}
PYTHON=${PYTHON:-python3}

echo "== Compiling pure-Java core =="
rm -rf build/test-classes
mkdir -p build/test-classes
"$JAVAC" -encoding UTF-8 --release 8 -d build/test-classes \
  src/dev/warage/padremote/ThemeMode.java \
  src/dev/warage/padremote/IconChoice.java \
  src/dev/warage/padremote/GlassOpacity.java \
  src/dev/warage/padremote/GlassSliderTrack.java \
  src/dev/warage/padremote/UiScale.java \
  src/dev/warage/padremote/UiSpec.java \
  src/dev/warage/padremote/LiquidGlassTabBarModel.java \
  src/dev/warage/padremote/NarrowLayout.java \
  src/dev/warage/padremote/SingleFlight.java \
  src/dev/warage/padremote/UpdatePopup.java \
  src/dev/warage/padremote/Lang.java \
  src/dev/warage/padremote/AppUpdater.java \
  src/dev/warage/padremote/InstallCheck.java \
  src/dev/warage/padremote/UpdateCheck.java \
  src/dev/warage/padremote/AccordionPrefs.java \
  src/dev/warage/padremote/UpdateHistory.java \
  src/dev/warage/padremote/UpdateStorage.java \
  src/dev/warage/padremote/UpdateProgress.java \
  src/dev/warage/padremote/DownloadHistory.java \
  src/dev/warage/padremote/RemoteProtocol.java \
  src/dev/warage/padremote/PairingCode.java \
  src/dev/warage/padremote/RemoteLink.java \
  src/dev/warage/padremote/RemoteClient.java \
  src/dev/warage/padremote/PcProfiles.java \
  src/dev/warage/padremote/WakeOnLan.java \
  src/dev/warage/padremote/TrackpadMath.java \
  src/dev/warage/padremote/ClipHistory.java \
  src/dev/warage/padremote/KeyLock.java \
  src/dev/warage/padremote/ShortcutPresets.java \
  src/dev/warage/padremote/QuickChips.java \
  src/dev/warage/padremote/ProfileStatus.java \
  src/dev/warage/padremote/ConnectionDiagnostics.java \
  src/dev/warage/padremote/RemoteBackup.java \
  src/dev/warage/padremote/RestoreDelta.java \
  src/dev/warage/padremote/SafePrefs.java \
  src/dev/warage/padremote/AppFacts.java \
  src/dev/warage/padremote/TextLimits.java \
  src/dev/warage/padremote/ScreenFit.java \
  src/dev/warage/padremote/SecretMask.java \
  src/dev/warage/padremote/ConnectionRecovery.java \
  src/dev/warage/padremote/ConnectionQuality.java \
  src/dev/warage/padremote/DiagnosticReport.java \
  src/dev/warage/padremote/NumberRules.java \
  src/dev/warage/padremote/HomeWidget.java \
  tests/dev/warage/padremote/PadRemoteTest.java

echo "== Running JVM unit tests =="
"$JAVA" -cp build/test-classes dev.warage.padremote.PadRemoteTest

echo "== Running Python PC server tests =="
"$PYTHON" -m unittest discover -s tests/pc-server -p 'test_*.py'

echo "== Checking Python sources compile =="
"$PYTHON" -m py_compile pc-server/padremote_server.py pc-server/padremote_core.py pc-server/padremote_win.py pc-server/padremote_qr.py

echo ""
echo "ALL TESTS PASSED"
