# Third-party notices

PadRemote is licensed under **GPL-3.0-only** (see `LICENSE`). Its Android UI reuses the polished
Liquid Glass design system developed for the PadFont / PadCTS twin apps, which in turn adapts work
from the project below.

## wolfdate25/ember (GPL-3.0-only)

- Source: <https://github.com/wolfdate25/ember>
- License: GNU General Public License v3.0 only
- What PadRemote adapts (through the PadFont / PadCTS design system):
  - `src/dev/warage/padremote/Views.java`, `ThemePreference.java`, `ThemeMode.java`,
    `AmbientBackground.java`, `LiquidGlassDrawable.java`, `GlassDock.java`, `GlassOpacity.java`,
    `GlassSliderTrack.java`, `NarrowLayout.java`, `IconChoice.java`, `LauncherIcons.java`,
    `Lang.java`, `Languages.java`, `AppUpdater.java`, `UpdateCenter.java`, `UpdatePopup.java`,
    `UpdateProvider.java`, `SingleFlight.java`, `res/values*/colors.xml`, `res/values*/styles.xml`,
    `res/drawable/op_dialog_background.xml` and the `op_ic_*` vector icon layout — semantic
    `op_*` palette, dark/light/auto theme, rounded glass cards, status pills, callouts and the
    floating capsule navigation dock.
  - PadRemote adds its own neutral white/dark background, its own five launcher icons, and the
    PadRemote-specific screens, protocol client, trackpad view and tests.

## PadRemote's own parts (GPL-3.0-only)

- `pc-server/` — the Windows PC companion server (Python 3.9+, standard library only, Win32
  `ctypes` input) including the dependency-free QR encoder `padremote_qr.py`.
- `pc-server/web/` — the iPhone PWA served by the PC server.
- `src/dev/warage/padremote/RemoteProtocol.java`, `RemoteClient.java`, `RemoteLink.java`,
  `TrackpadMath.java`, `ClipHistory.java`, `TrackpadView.java`, `RemotePrefs.java`,
  `MainActivity.java` and the PadRemote sections of `Lang.java`.
