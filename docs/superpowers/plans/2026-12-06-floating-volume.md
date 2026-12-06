# Floating Volume Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An installable APK that shows a persistent, draggable, vertical media-volume slider overlay, dismissed only by dropping it on a bottom-center target.

**Architecture:** A launcher `MainActivity` checks the overlay permission and starts `VolumeOverlayService`, a foreground service. The service adds two `TYPE_APPLICATION_OVERLAY` windows: the slider and a dismiss target that is shown only while dragging. Pure logic (level mapping, hit testing, clamping) lives in Android-free classes that are unit-tested with plain Java. Views are drawn in code (Canvas) so there are no XML layouts or drawables, and the only resources are the manifest and a generated launcher icon.

**Tech Stack:** Java 17 source, compiled with `--release 8`-compatible bytecode. android.jar API 34 from GitHub (Sable/android-platforms). aapt2 from npm `aaptjs3`, d8 from npm `d8-termux`, and an APK signer (apksigner jar or the npm `apk_sign_ts`), v1+v2 signed. A shell `build.sh` replaces Gradle.

**Spec:** `docs/design.md`

## Global Constraints
- minSdk 26, targetSdk 34, package `com.ahmed.floatingvolume`, app label "Floating Volume".
- Media stream only (`AudioManager.STREAM_MUSIC`). No auto-start on boot.
- Slider pill about 56dp × 220dp, dark and translucent, white level fill, speaker icon at the bottom (muted / low / high). No mute button; level 0 = muted.
- Notification is silent (IMPORTANCE_MIN/LOW channel) with a "Close" action.
- Foreground service type `specialUse` (API 34) with permissions FOREGROUND_SERVICE, FOREGROUND_SERVICE_SPECIAL_USE, SYSTEM_ALERT_WINDOW, POST_NOTIFICATIONS, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.

## Review Focus
1. Volume changed by hardware keys or another app: the slider must update within a frame. Covered by a `VOLUME_CHANGED_ACTION` receiver plus a ContentObserver, and checked manually.
2. A stream max other than 15 (Samsung 15, some devices 25/30/160): mapping must round-trip. Covered by `VolumeMathTest` with max = 1, 15, 25, 160.
3. Screen rotation or a widget dragged off-screen: position must be clamped inside the screen. Covered by `GeometryTest.clamp*`.
4. Opening the app while the slider is already showing: no duplicate window. The service guards with a `shown` flag, and `onStartCommand` is idempotent.
5. Overlay permission revoked while running, so `addView` throws: stop the service gracefully instead of crashing (try/catch around addView, then stopSelf).

---

### Task 1: Toolchain + build script producing a signed hello APK
**Files:** Create `tools/` (downloaded, untrusted, not committed), `build.sh`, `keystore` (generated).
- [ ] Fetch android.jar (API 34), aapt2 (linux-x64 from aaptjs3), d8 jar (d8-termux), and a signer into `tools/`.
- [ ] `build.sh`: aapt2 link manifest+res, then javac against android.jar, then d8 to classes.dex, then zip, then zipalign-free signing (v1+v2).
- [ ] Verify: `apksigner verify --verbose` (or the equivalent) reports v2 true, and `aapt2 dump badging` shows the package/sdk values above.

### Task 2: Pure logic + tests
**Files:** `src/com/ahmed/floatingvolume/VolumeMath.java`, `Geometry.java`; `test/…Test.java` run with plain `java -ea`.
- Produces: `VolumeMath.levelFromFraction(float f, int max) -> int` (f is clamped to 0..1 and rounded; f is 0 at the bottom). `VolumeMath.fractionFromLevel(int level, int max) -> float`. `VolumeMath.iconState(int level, int max) -> int` (0 muted, 1 low ≤ 50 %, 2 high). `Geometry.clamp(int v, int min, int max)`. `Geometry.inCircle(float px, float py, float cx, float cy, float r) -> boolean`. `Geometry.fractionFromTouchY(float y, float top, float bottom) -> float`.
- [ ] Tests: round-trip for every level with max ∈ {1,15,25,160}. f=0 gives 0 (mute) and f=1 gives max. Out-of-range f is clamped. iconState boundaries. inCircle edge cases. fractionFromTouchY gives 1 at the top and 0 at the bottom, clamped. Run them and watch them fail, implement, then watch them pass.

### Task 3: Overlay views
**Files:** `SliderView.java` (draws the pill, fill, grip and speaker icon; reports `onLevelPicked(float fraction)` for the track and `onHandleDrag(dx, dy, rawX, rawY)` / `onHandleRelease(rawX, rawY)` for the handle areas), `DismissTargetView.java` (circle with an X; `setHot(boolean)` enlarges it).

### Task 4: Service + activity + manifest
**Files:** `VolumeOverlayService.java`, `MainActivity.java`, `AndroidManifest.xml`, `res/mipmap-*/ic_launcher.png` (generated with Python/PIL).
- The service handles the foreground notification with a Close action, both windows, the volume receiver, saving and restoring position in SharedPreferences, the dismiss hit test on release (`Geometry.inCircle` against the target centre with radius about 56dp), and clamping in `onConfigurationChanged`.
- The activity: if `Settings.canDrawOverlays` is true, start the service and `finish()`. Otherwise it shows a code-built screen with "Grant overlay permission" and "Disable battery optimization" buttons, and re-checks in `onResume`. It asks for POST_NOTIFICATIONS on API 33+.
- [ ] Build the APK and verify with badging and the signature check. Deliver `FloatingVolume.apk`.
