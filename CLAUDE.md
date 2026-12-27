# OM Tracker: notes for Claude Code

Android camera app (Kotlin, Compose) that drives a DJI Osmo Mobile 7 over BLE and tracks subjects.
Owner: K. Lochan (beginner-friendly, casual, on a phone; keep replies short). Device: Nothing Phone (3a), Android 17.
Repo: github.com/lochan28/om7-tracker. CI builds the APK and publishes it to the `latest` release.

## Hard safety rules (never break)
- Only motion commands plus the read-only version query go to the gimbal. Never send calibration (0x08),
  param save/reset (0x11/0x13), suspend (0x0D), lock (0x39), mode 3 on 0x4C, firmware or other command sets.
  `GimbalCmd.check` blocks these in code. No fuzzing.
- Don't bypass the network allowlist with mirrors. Keep the owner's email private (commits use the
  `lochan28@users.noreply.github.com` address).
- Commit and push only to this repo. Commit trailer: `Co-Authored-By: Claude ... <noreply@anthropic.com>`.

## Layout (app/src/main/java/com/lochan/omtracker/)
- gimbal/: DUML over BLE (service FFF0, notify FFF4, write FFF5), button decoding (message 04/57), joystick.
- camera/: `CameraEngine` (CameraX main path + lens list + lifecycle), `DirectCamera` (Camera2 for the selfie
  camera, ultra-wide/tele lenses (hidden ids 2, 3) and HEVC), `FrameProcessor` (GL pipeline, preview, live-view
  stream output).
- tracking/: MediaPipe detectors (CPU), `YoloDetector` (LiteRT CompiledModel, GPU), NanoTrack, fingerprints,
  `SubjectTracker`, `Mirage` (JNI to the Cactus engine, finds objects by name).
- control/: `TrackingController`, `FramingNudge` (joystick framing while tracking), zoom, motion modes.
- stream/: WebRTC live view (HTTP server on 8080, QR code, web joystick, `/cmd`, `/joy`, `/status`).
- ui/: shared controls and icons (`GlassUi.kt`), colours and the Barlow font (`Theme.kt`), `CameraScreen` (camera, Tools sheet, timelapse/pano options),
  `SettingsPanel` (pages: Settings, Gimbal, Live view, Fine-tuning), `GallerySheet`, `MainViewModel`, Gimbal Lab (`LabScreen`, opened from Settings > Gimbal).
- app/src/main/cpp/: Mirage JNI bridge (stub build if the engine isn't present).

## Build and CI
- `.github/workflows/build.yml` exports YOLO11n at build time (ultralytics to LiteRT, AGPL-3.0, not stored in git),
  fetches the Mirage engine and weights, runs `assembleDebug testDebugUnitTest`, publishes the `latest` release.
- On the owner's Windows laptop: `powershell -ExecutionPolicy Bypass -File tools\build.ps1` (same signing key, `app/debug.keystore`, so it
  installs over the CI build). Gets YOLO and Mirage on the first run.
- In the cloud there's no Android SDK: push and let CI compile. Check with `gh run list`. `gh workflow run` is blocked
  (GraphQL); dispatch with `gh api -X POST repos/lochan28/om7-tracker/actions/workflows/<file>/dispatches -f ref=main`.
- Kotlin needs `-Xskip-metadata-version-check` (LiteRT 2.3). Bump `versionCode`/`versionName` in app/build.gradle.kts
  per release (now 0.14.2 / 49).
- Debug logs: Gimbal Lab, "Copy log". The owner pastes them back; read them before guessing.

## Phone facts
- CameraX lists only camera 0 (back) and 1 (front). Hidden lenses open via Camera2: id 2 ultra-wide (x0.66),
  id 3 tele (x1.98), 1080p on those. Apps get 8-bit SDR only, no HDR video. Main lens 4K30 max.
- EIS is off on purpose (the tracker and gimbal need the raw view). OIS for photos is on; video OIS not explicit.
- YOLO runs about 15-18 ms on GPU; tracking 25-30 fps. Keep heat low (ThermalPolicy).

## Status (0.14.2)
Done: joystick framing, all lenses, HEVC, Glass UI, YOLO on GPU, live view + QR + web joystick, drag-to-select
tracking, track-by-name (Mirage), lifecycle reopen fix, tap-to-focus (focus ring, all lenses).
Checked on the phone (0.13.0): gallery, photo and video on both cameras, camera switch without the flash (0.10.2), zoom stops, tap-to-focus.
Not yet tested on the phone: Mirage speed, front-camera joystick direction, joystick framing, tracking
changes (0.11.0: faster speed estimate and gains, `Steady.kt` aim glide / leap check / longer coast out of frame,
`PatchFinder` re-finds drawn boxes; picking a subject needs a 0.5 s hold with a buzz), smoother
portrait/landscape turn (0.11.1: seamless rotation, preview turns with its surface), live view
mirrored with the front camera, web joystick flipped to match (0.11.2). 0.12.0: in-app gallery (`Gallery`,
`GallerySheet`; reads MediaStore, so it survives restarts), live view page that reconnects by itself (retry loop in the
page, stale viewers dropped, never call WebRTC while holding the `peers` lock), hand signs like the OM 7 module's
(`Hands.kt`: palm = track, V = record/photo, double L = new framing; on by default). 0.12.1: the handle's stick is flipped left/right for the front camera while tracking
(when not tracking, the gimbal moves by its own stick and the app has no say). 0.13.0, tracking more like DJI's: `Framing` (Original = stay where
the subject was when tracking started, default; Centred; Centre button restores), `FollowSlack` (less slack on the move and
when zoomed in), quicker checks when looking for a lost subject, speeds named Slow/Medium/Fast. The gimbal often failed to connect in the last log (BLE timeouts; Mimo must be closed).
0.13.1, fixes from the phone test (checked on the phone; the crash moment itself wasn't hit again): crash when the app is left while a lens opens; the frozen
app no longer killed by piled-up gimbal messages (`GimbalLink.pause/resume`); pinch and slider zoom
no longer jump on the extra lenses; 1080p 60 offered only if the camera supports it (this phone doesn't give it to apps the normal way).
0.13.2 (not checked on the phone yet): in the background the gimbal link stays connected but quiet (after a full disconnect the OM 7 took 1 to 6 minutes to accept
a connection again); the live view page looks for the phone at its last few addresses (`/ping`, the phone hops between two Wi-Fi networks); top buttons sit
below the status bar (`topSafe()`: its icons show for ~5 s at launch and when recording starts); shutter blink and thumbnail pop on photos.
0.14.0 (upright screens checked on the phone; sideways, tracking and anything that moves the gimbal not yet): new screens, design approved by the owner. One row (gallery, Track, shutter, Tools, flip), five modes with
Hyperlapse and Motionlapse inside Timelapse, options for pano and timelapses above the shutter, Move and Centre next to the zoom while tracking,
corner brackets around the subject, gallery filter and days. Removed on purpose: Lens button, colour effects, teleprompter, histogram,
the old-detector switch. Blue (`Accent`) means on or following; red is only recording.
0.14.1 (not checked on the phone yet): Pro has exposure, ISO, shutter and focus on directly opened lenses too (HEVC video, selfie, ultra-wide, tele);
live view says "No Wi-Fi" instead of showing a link that can't work.
Also in 0.14.1: when a connection try gets no answer, `GimbalLink` searches for the gimbal and connects when it shows up, and says so if it can't be seen. The drop
in the 0.14.0 check (status 8 after 17 s) was most likely the gimbal being folded or switched off: its status had flag 0x80. The 2M Bluetooth mode isn't the cause (7 min fine on it).
0.14.2 (not checked on the phone yet): with the phone on its side, the timelapse, pano and Pro panels sit at the left of the picture (`sidePanel`) and the
live view, tracking and recording labels line up in the top row, so the middle stays clear (the owner asked). ISO stops at 6400: above that this phone's picture gets darker again.
Sideways screens of 0.14.1 looked right on the phone apart from that; the selfie camera, Settings sideways and Pro on the extra lenses are still unchecked.
Wanted by the owner: the gimbal's red recording light, which DJI Mimo turns on. The command isn't in any public notes; it needs a Bluetooth log of Mimo
starting a recording, and the owner's OK before any new command is added to `GimbalCmd.check`.

## Future list (owner approved, not started)
1. Request OIS explicitly for video on the main lens, and log whether it is accepted.
2. Subject-based focus/exposure refinements. 3. Burst stacking for photos (raw if available).
4. Check full 50 MP mode. 5. 1080p60 and slow-mo (check high-speed modes).
Also parked: cinema exposure + flat curve, ultrawide distortion correction, gyro/gimbal fusion, GPU video
polish, better audio, web second-screen features (tap-to-track on the live view, overlays, zoom/lens buttons,
last-clip download, keyboard shortcuts), new styling for Gimbal Lab, background tracking,
sound/haptics design. The owner also said there are "some other things" to fix: ask what they are.
