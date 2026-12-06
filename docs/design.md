# Floating Volume — short design

## Intent
Android's native volume panel hides itself after a few seconds. Ahmed wants a media-volume slider
that stays on screen until he deliberately dismisses it, by dragging it onto a target at the
bottom-center of the screen.

## Goals
- Opening the app shows a floating, vertical media-volume slider over everything (Option A look, like the native panel).
- The slider never auto-hides.
- Sliding to the bottom mutes, with no separate mute button.
- The slider can be dragged anywhere on screen.
- Dropping it on a bottom-center "X" target closes it and stops the app.
- Delivered as an installable APK.

## Non-goals
- Controlling other streams (ring, alarm, notification): media only.
- Starting automatically on boot.
- Settings screens, themes or Play Store publishing.

## Anti-goals
- The slider disappearing on its own, without being dragged to the target.
- Fighting with the hardware volume keys: the slider must follow volume changes made elsewhere.

## Constraints
- Needs the "Display over other apps" permission (SYSTEM_ALERT_WINDOW).
- A foreground service with a silent, low-priority notification keeps it alive.
- Targets Android 8.0+ (minSdk 26).
- Built in the cloud workspace without Google's SDK servers, using android.jar from GitHub, d8/aapt2 from npm, and a debug-style self-signed key.

## Approaches
1. **Overlay window from a foreground service (chosen).** Simple permission; a notification is required;
   aggressive OEMs may kill it, which turning off battery optimization fixes.
2. Accessibility-service overlay. No notification and very hard to kill, but heavier setup
   (restricted-settings step on Android 13+, scary warning). Rejected for setup friction.

## Decided by Ahmed
- Option A: always-open vertical slider.
- No mute button; mute = slide to bottom.
- Approach 1.

## Builder's calls (Claude's proposals)
- **Look:** a rounded dark pill about 56dp wide and 220dp tall, slightly translucent, with a white fill
  showing the level. A speaker icon at the bottom changes with the level (muted / low / high).
- **Moving vs. adjusting:** touching the track sets the volume (tap-to-jump plus drag).
  The speaker-icon area and a small grip at the top act as the handle that moves the whole widget.
- **Dismiss:** while you drag the handle, a circular "X" target fades in at the bottom-center.
  It grows when the widget is over it, and dropping there closes the slider and stops the service.
- **Sync:** the slider follows hardware-key and other volume changes in real time.
- **Position:** the last position is remembered for the next launch.
- **Launching:** opening the app checks the permission (showing a short screen with a "Grant" button if it's
  missing), starts the slider, and closes itself. If the slider is already showing, opening the app again does nothing.
- **Notification:** silent and minimal, with a "Close" action as a fallback way to stop the slider.
- **Battery optimization:** the permission screen also has a button to turn it off for the app.
