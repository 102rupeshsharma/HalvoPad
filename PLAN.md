# Halvopad — build plan

Halvopad is an Android app that turns the phone into a Bluetooth mouse for a PC. The name comes from "halves" + "pad", because the screen is split into two halves. This file is the full brief. It is built in 7 phases, and each phase ends with tests.

## How to use this file

For the person handing this to Claude:

1. Open Claude Code in this folder (`D:\MyWorkspace\HalvoPad`). The project was built here; an older copy of this file in `D:\kcGlobed\Projects\Halvopad` is not kept up to date.
2. Say: **"Read PLAN.md and do Phase 0."**
3. When Claude finishes a phase, it gives you a short test list. Do it with your phone and PC, then tell Claude which lines passed and which failed.
4. When every line passes, say: **"Do the next phase."**

A new Claude session remembers nothing. The Status table below tells it where the project stands, so a new session per phase is fine.

## Status

The builder updates this table at the end of every phase.

**2026-12-15: all phases built before any phone results, at the person's request** ("complete all the phases first and then let me know, with proper testing"). Rule 1 (one phase at a time) was set aside for this. No phase is "done" until the person runs its phone checklist (rule 3). Run the checklists in order, 0 first: if 0.3 says NO, the rest is moot.

| Phase | What | State | Date | Notes |
|---|---|---|---|---|
| 0 | Setup and phone check | built, waiting for phone checklist | 2026-12-14 | Emulator: allow, deny, deny twice, Bluetooth off/on, Copy all work, no crash. The "Mouse mode supported" line is on the Connect screen (tap the top bar's status line). |
| 1 | Connect to the PC as a mouse | built, phone check in progress | 2026-12-15 | **First phone report (1.0.0):** the app said "Connected" to a PC that was paired before, but the PC showed no mouse, and the PC listed the phone's own name. Fixed in 1.0.1 (see "Pairing" and "Name on the PC" in Technical notes). **Second report (1.0.1):** after "Make phone visible" the PC did not list the phone; 1.0.2 adds the Windows 11 tip and "Find my PC" (see "PC does not list the phone"). **Third report:** the person also uses ZORIN on the phone (see "ZORIN on the same phone"); 1.0.3 handles the clash. **2026-12-15: the person chose to continue Halvopad (not merge into ZORIN, not share one pairing) and removed the ZORIN pairing from the PC.** Next: pair with Halvopad 1.0.3, then run 1.1 again. `tools/mouse-test.html#selftest` passes in headless Edge. Emulator: permission, Ready, Make phone visible, background → Android unregisters → registers again on return, Bluetooth off/on, no crash. Connecting to a real PC needs the phone. |
| 2 | Move the pointer | built, waiting for phone checklist | 2026-12-15 | G1, G5, G6, G12, G13 unit-tested. Touchpad is the launcher screen: full screen, immersive, screen kept on, portrait (emulator: stayed portrait with the phone turned), edge swipes in the protected band did not fire Back (emulator, gesture navigation). Speed: `core/PointerSpeed.kt`, default level 5; tune after 2.3/2.4. |
| 3 | Click areas | built, waiting for phone checklist | 2026-12-15 | G2, G3, G4, G7, G14, G15 unit-tested; view tests for two fingers at once. Emulator: LEFT lights while held. Vibration 20 ms, setting to turn it off. |
| 4 | Two-finger scroll | built, waiting for phone checklist | 2026-12-15 | G8, G9, G10, G11, G16 unit-tested, including carried remainder and the lifted finger. Scroll speed (level 5 = 24dp per step) and reverse settings. |
| 5 | Reliability and settings | built, waiting for phone checklist | 2026-12-15 | Connects to the last PC by itself 0.3 s after Ready, then retries at 2, 4, 8, 16, 30 s; explicit Disconnect turns this off until the next Connect. Settings screen saves at once (Robolectric + emulator). First-run help shown once. Log keeps 500 lines. Emulator: Home → back re-registers in 0.2 s; a remembered PC that is no longer paired is forgotten safely. |
| 6 | Final acceptance test | built, waiting for the acceptance run | 2026-12-15 | `README.md` with a Download link. Version 1.0.3. `testDebugUnitTest` 182 tests 0 failures (146 unit + 36 Robolectric on API 37), `lintDebug` 0 errors, 7 warnings (6 cosmetic ButtonStyle, 1 newer Gradle). APK: `D:\MyWorkspace\HalvoPad\download\Halvopad.apk` (refresh with `gradlew updateDownload`). |

Phone model and Android version: _fill in during Phase 0_

## What we are building

The phone pairs with the PC over Bluetooth and shows up as a normal mouse. Nothing is installed on the PC.

The app has one main screen, locked to portrait:

```
┌───────────────────┬───────────────────┐
│                   │                   │
│                   │                   │
│     MOVE AREA     │     MOVE AREA     │
│    (left half)    │   (right half)    │
│                   │                   │
│  one finger moves │  two fingers here │
│    the pointer    │     = scroll      │
│                   │                   │
├───────────────────┼───────────────────┤
│    LEFT CLICK     │    RIGHT CLICK    │
│   (highlighted)   │   (highlighted)   │
└───────────────────┴───────────────────┘
```

- One line down the centre splits the screen into a left half and a right half.
- The bottom strip holds two highlighted click areas: left click on the left, right click on the right.
- Everything above the strip is the move area. One finger anywhere in it moves the pointer.
- Two fingers held in the right half of the move area are the scroll wheel. Sliding them up or down scrolls.
- Holding the left click area with one finger and moving another finger drags.

The person looks at the PC while using it, not at the phone. Every design choice should help them find the areas without looking.

## Decisions already made

- The app is called **Halvopad**. Use `com.halvopad.app` as the package name.
- Kotlin, plain Android Views (no Compose), single module.
- `minSdk 28` (Android 9). The Bluetooth mouse feature does not exist below that.
- Portrait only, locked.
- Dark screen by default, to save battery, because the screen stays on.
- A debug APK is enough. This is for personal use, not the Play Store.

## Not in this version

Keyboard, middle click, horizontal scroll, pinch zoom, landscape, more than one PC at a time, iPhone, Play Store release. Do not build these unless the person asks.

## Rules for the builder

1. **One phase at a time.** Stop at the end of each phase and hand over the phone checklist.
2. **You cannot test Bluetooth yourself.** The emulator cannot pair with the real PC. (Checked 2026-12-14: the API 37 emulator does accept `registerApp` as a mouse, so "YES" on the emulator proves nothing about the phone. Use the emulator only to check that screens open and nothing crashes.) Only the person can run the phone checklists. Never mark a phone check as passed on your own.
3. **A phase is done only when** the build passes, every automated test passes, and the person has reported the phone checklist results. Paste the real test summary. If something fails, say so.
4. **Keep the logic pure.** Gesture rules, report encoding and connection state must not import `android.*`, so they run as fast unit tests on the PC.
5. **Test every gesture rule.** Each rule in "Gesture rules" has an ID. Write at least one unit test per rule, with the ID in the test name.
6. **Stay inside the phase.** No features from later phases, and nothing from "Not in this version".
7. **Fix failures before moving on.** If a phone check fails, ask the person for the in-app log (Copy button) and fix it inside the same phase.
8. **Keep this file true.** Some facts in "Technical notes" are marked *verify*. If the real phone behaves differently, correct this file and carry on.
9. **Update the Status table** at the end of each phase, with the date and anything the next session must know.

## Environment

Checked on 2026-12-14:

- Windows 11. Shells: PowerShell 5.1 and Git Bash.
- Android Studio: `C:\Program Files\Android\Android Studio`
- Java: not on PATH. Use the one inside Android Studio: set `JAVA_HOME` to `C:\Program Files\Android\Android Studio\jbr` when running Gradle.
- Android SDK: `%LOCALAPPDATA%\Android\Sdk`. `ANDROID_HOME` is not set, so write `sdk.dir` into `local.properties`.
- Installed in the SDK: platform `android-37.0`, build-tools `36.0.0` and `37.0.0`, platform-tools (adb), emulator.
- `adb` is not on PATH. Call it by full path: `%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`.
- The SDK command-line tools (`sdkmanager`) are not installed. If another SDK platform is needed, ask the person to install it from Android Studio → SDK Manager.
- The first Gradle build needs internet to download the wrapper and libraries.

Chosen in Phase 0 (2026-12-14), because they were already in the local Gradle cache:

- Android Studio 2026.2.2. Its `jbr` is Java 25.
- Gradle 9.6.0 (wrapper), Android Gradle Plugin 9.5.3. AGP 9 compiles Kotlin itself ("built-in Kotlin", Kotlin 2.2.10), so no Kotlin plugin is applied.
- `compileSdk` and `targetSdk` 37. No AndroidX libraries: the app uses the platform `Activity` and Views. Tests use JUnit 4.13.2 and Robolectric 4.18.1, which runs the view tests on API 37 (`app/src/test/resources/robolectric.properties`).
- Emulator: AVD `Medium_Phone_API_37.0` exists (useful only for "does it launch" checks).

Build and test from PowerShell in the project folder:

```
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

The APK is `app\build\outputs\apk\debug\app-debug.apk`. `.\gradlew.bat updateDownload` copies it to `download\Halvopad.apk`, which the README's Download link points to (`download/Halvopad.apk?raw=true`: on GitHub that downloads the file directly). Run it after any change that should reach the download, and bump `versionName` in `app/build.gradle.kts` and in the README's two download lines.

To install on the phone: turn on USB debugging and use `adb install`, or copy the APK file to the phone and open it.

## Technical notes

- **API:** `BluetoothHidDevice` (API 28+). Get it with `BluetoothAdapter.getProfileProxy(..., BluetoothProfile.HID_DEVICE)`, then `registerApp(...)` with SDP settings using `SUBCLASS1_MOUSE` and a standard mouse report descriptor.
- **Report format:** 4 bytes, sent with `sendReport`.

  | Byte | Meaning | Range |
  |---|---|---|
  | 0 | Buttons: bit 0 = left, bit 1 = right, bit 2 = middle (unused) | 0–7 |
  | 1 | Pointer movement X, relative | −127 to 127 |
  | 2 | Pointer movement Y, relative | −127 to 127 |
  | 3 | Wheel, relative. Positive = scroll up | −127 to 127 |

- **Permissions:** Android 12 and newer need `BLUETOOTH_CONNECT` at runtime, and `BLUETOOTH_ADVERTISE` to make the phone visible. Android 9–11 need `BLUETOOTH` and `BLUETOOTH_ADMIN`.
- **Phone support** (*verify in Phase 0*): some phone makers switch this Bluetooth profile off. Then the profile never arrives, or registration fails.
- **Background** (*verify in Phase 1*): Android is expected to unregister the mouse when the app leaves the foreground. Plan to register again when the app comes back. *Confirmed on the API 37 emulator, 2026-12-15:* Android unregistered the mouse 0.3 s after Home was pressed, and the app registered again 0.5 s after coming back. Any PC connection drops with it, so Phase 5 has to reconnect on return (or keep the app in the foreground some other way). Still to confirm on the phone.
- **Pairing** (*verify in Phase 1*): the usual working order is: app registered and phone visible → on the PC, add a Bluetooth device → pick the phone. If the phone and PC were paired before, Windows may remember the old service list. Remove the pairing on both sides and pair again while the app is open. *Confirmed by the person, 2026-12-15:* with a PC that was already paired, the app showed the PC and said "Connected", but the PC showed no mouse. Handled in 1.0.1: the Connect screen marks PCs paired before the mouse was registered ("paired before Halvopad was ready"), and **Pointer not moving on the PC?** gives the re-pair steps and opens the phone's Bluetooth settings (apps cannot unpair by themselves). `HidMouse` remembers a PC as "knows the mouse" when it pairs while the mouse is registered, or when the PC opens the mouse connection itself. QoS for reports now matches Google's WearMouse sample.
- **PC does not list the phone** (*reported by the person 2026-12-15, 1.0.1*): after "Make phone visible", Windows' *Add device* did not show the phone. Two known causes: Windows 11 hides phones unless Settings → Bluetooth & devices → Devices → *Bluetooth devices discovery* is **Advanced** (Microsoft support), and Windows never lists a device it still has paired. Handled in 1.0.2: the Connect screen shows the Windows tip, a live "Visible to PCs for m:ss" line, and **Find my PC**: the phone searches (`startDiscovery`; BLUETOOTH_SCAN `neverForLocation` on 12+, location on 9–11) and pairs with the tapped PC (`createBond`) while the mouse is registered, then connects. This is how Google's WearMouse sample pairs, and it works with Windows. The PC must have its Bluetooth settings page open to be found. Not yet tried on the person's PC.
- **ZORIN on the same phone** (*found 2026-12-15*): the person also uses ZORIN (`com.ps2gamepad`, their own app, source in `D:\MyWorkspace\PadLink_Emulator`), which makes the phone a Bluetooth HID **gamepad** (report ID 1 input, 2 rumble). This is the most likely cause of both phone reports: the PC had the phone paired as the ZORIN gamepad, so Windows ignored Halvopad's mouse reports and did not list the phone in *Add device*. Facts: Android allows one HID device app at a time; Windows stores one HID descriptor per phone address, read at pairing. So on one PC only the app paired last works, and switching needs pairing again. Handled in 1.0.3: mouse report ID moved from 1 to **3** (clear of ZORIN's 1 and 2); a refused or unconfirmed registration is now an ERROR ("another app is probably using Bluetooth controller mode"), retried by itself after 1, 2, 4, 8 s (`RegisterRetry`), never "Mouse mode supported: NO" (NO now only when the profile itself is missing); the Connect screen detects ZORIN (`<queries>` + `OtherControllerApps`) and explains the clash. ZORIN also renames the phone ("ZORIN"); Halvopad's rename/restore chain stays compatible (it restores whatever name was there). Emulator: ZORIN 3.15.0 crashed on launch (NullPointerException on its `hid-sender` thread), so the hand-over itself was not reproduced; Halvopad detected ZORIN and registered fine. A shared descriptor (gamepad + mouse in both apps) would let one pairing serve both apps; that needs a change in ZORIN too, and the person has not decided.
- **Name on the PC** (*added 2026-12-15, the person asked for it*): a PC lists the phone under its Bluetooth name. While Halvopad is on screen the phone is renamed "Halvopad" (`BluetoothAdapter.setName`), and its own name is saved and put back when Halvopad leaves the screen (`core/BluetoothNaming.kt`, `bt/BluetoothName.kt`). Setting: "Show as Halvopad on the PC", on by default. The PC reads the name while pairing, so a PC paired earlier shows the new name only after pairing again. Emulator: confirmed in `dumpsys bluetooth_manager`.
- **Android gestures:** the back swipe from the screen edges and the notification pull-down can steal touches. Use immersive full-screen mode, plus `setSystemGestureExclusionRects` (API 29+, limited to 200dp per edge). *Built:* the 200dp band on each side edge sits in the middle of the move area (`TouchpadView.updateGestureExclusion`). Outside that band a swipe from the very edge may still be Back on some phones; if 2.6 fails, move the band to where the thumb rests.
- **Speed:** do not block the touch thread. Send reports from one background thread and merge movement that queues up.

## Code structure

| Folder | Holds | Android imports? |
|---|---|---|
| `core/` | `MouseReport` (encoding), `GestureEngine` (G1–G16), `Layout` (regions), `PointerSpeed`, `ReportMerger` (the send queue), `Connection` (state rules), `AutoConnect`, `Settings` + `SettingsCodec`, `MouseSink` and `PcMemory` interfaces, `TestPatterns` (the Phase 1 test buttons) | No |
| `bt/` | `HidMouse`: the real `MouseSink`, built on `BluetoothHidDevice`; connects to the last PC by itself | Yes |
| `ui/` | `TouchpadActivity` (launcher) + `TouchpadView`, `ConnectActivity` (status, pairing, paired PCs, test buttons, log), `SettingsActivity`, `SettingsStore`, `Haptics`, `AppLog` | Yes |
| `tools/` | `mouse-test.html`: a page for the PC browser that counts mouse events | — |

`GestureEngine` takes plain touch input (finger id, x, y, time, down/move/up/cancel, plus the screen regions) and calls `MouseSink`. Tests use a fake `MouseSink` that records what it was told.

## Gesture rules

Regions: the click strip is the bottom 22% of the screen height (at least 96dp, adjustable in settings). The left half of the strip is the left button and the right half is the right button. The rest of the screen is the move area, split into left and right halves by the centre line.

| ID | Rule |
|---|---|
| G1 | A finger's job is fixed by where it first touched. It keeps that job until it lifts, even if it slides into another region. |
| G2 | Finger down on the left click area → left button down at once. Finger up → left button up. |
| G3 | Same for the right click area and the right button. |
| G4 | Two fingers on the same click area: the button goes down once and stays down until the last finger lifts. |
| G5 | One finger in the move area moves the pointer by finger movement × speed. Touching down sends no movement, so the pointer never jumps. |
| G6 | Movement larger than 127 in one step is split over several reports. Fractions are carried to the next step. Nothing is lost. |
| G7 | While a button is held, movement reports carry that button bit. This is drag. |
| G8 | Two fingers that both touched down in the right half of the move area start scroll mode. In scroll mode the pointer does not move. |
| G9 | In scroll mode, the average vertical movement of the two fingers becomes wheel steps: 1 step per 24dp (adjustable), remainder carried. Fingers up = wheel up. A setting reverses it. |
| G10 | Scroll mode ends when either finger lifts. The finger left on the screen does nothing until it lifts too. |
| G11 | A second finger in the move area that does not qualify for scroll (one of the two started in the left half) is ignored. The first finger keeps moving the pointer. |
| G12 | A tap in the move area does nothing. Clicks come only from the click areas. |
| G13 | When touches are cancelled or the screen leaves the foreground, every held button is released and all state resets. A button must never stay stuck down on the PC. |
| G14 | If the connection drops while a button is held, state resets. After reconnecting, no button is down. |
| G15 | Left and right can be held at the same time. |
| G16 | A third finger during scroll mode is ignored. |

## Test levels

| Level | What | Who runs it | How |
|---|---|---|---|
| 1 | Unit tests: report encoding, every gesture rule, scroll and speed maths, connection state | Builder, on the PC | `gradlew testDebugUnitTest` |
| 2 | View tests: fake touch events into `TouchpadView` with a fake `MouseSink`. Checks region positions, several fingers at once, and cancel | Builder, on the PC | Robolectric. If it does not support the installed SDK level yet, pin the test SDK to the newest one it supports |
| 3 | Phone checklist for the phase | The person | Phone + PC + `tools/mouse-test.html` open in the PC browser |
| 4 | Final acceptance run | The person | Phase 6 |

`tools/mouse-test.html` is one self-contained file. It shows counters for left down/up/click, right click (with the browser menu blocked), double click, wheel steps up and down, a box to drag, a tall area to scroll, and a Reset button. It turns "it feels right" into numbers the person can read out.

---

## Phase 0 — Setup and phone check

**Goal:** prove the project builds and that this phone can act as a Bluetooth mouse. This is the go / no-go gate.

**Build**
- New Android project: app name "Halvopad", package `com.halvopad.app`, Kotlin, Views, `minSdk 28`, Gradle wrapper, `.gitignore`, `git init`.
- One screen that shows: phone model, Android version, Bluetooth on or off, permission state, and **"Mouse mode supported: YES / NO"**. The answer must come from really requesting the HID device profile and registering, not from the Android version.
- An in-app log with a Copy button. Every later phase writes to it.
- Unit test setup with one real test.

**Automated tests:** `assembleDebug` and `testDebugUnitTest` both pass.

**Phone checklist**
| # | Do this | Expect |
|---|---|---|
| 0.1 | Install the APK and open it | App opens, no crash |
| 0.2 | Allow the Bluetooth permission when asked | Screen updates, no crash |
| 0.3 | Read the support line | "Mouse mode supported: YES" |
| 0.4 | Deny the permission (reinstall to retry) | A clear message, no crash |

**If 0.3 says NO:** stop. Send the log to Claude. This phone cannot do it, and the choice is another phone or a different design (Wi-Fi plus a helper program on the PC). That is the person's decision.

**Done when:** all four lines pass and the phone model and Android version are written into the Status section.

---

## Phase 1 — Connect to the PC as a mouse

**Goal:** the PC sees the phone as a mouse, and test buttons in the app move and click the real pointer.

**Build**
- `MouseReport` encoding with unit tests.
- `HidMouse`: register, connection callbacks, send reports, connect to a paired PC, disconnect.
- Connection states shown on screen: Bluetooth off, no permission, not supported, getting ready, ready (waiting for PC), connecting, connected (with PC name), error.
- Connect screen: status, a "Make phone visible" button, the list of paired devices with a Connect button, a Disconnect button.
- Test buttons: "Move in a square", "Left click", "Right click", "Scroll up 3", "Scroll down 3".
- `tools/mouse-test.html`.

**Automated tests:** encoding (button bits, negative values, limits, splitting large movement) and connection state changes with a fake.

**Phone checklist** (open `mouse-test.html` on the PC first)
| # | Do this | Expect |
|---|---|---|
| 1.1 | On the PC: Settings → Bluetooth & devices → Add device → Bluetooth → pick the phone | Pairs. App shows "Connected" and the PC name |
| 1.2 | Tap "Move in a square" | Pointer draws a square and ends near where it started |
| 1.3 | Tap "Left click" 10 times | Test page shows 10 left clicks, 0 right |
| 1.4 | Tap "Right click" 10 times | Test page shows 10 right clicks |
| 1.5 | Tap "Scroll down 3", then "Scroll up 3" | Test page shows 3 steps down, 3 steps up |
| 1.6 | Tap Disconnect, then Connect | Reconnects without pairing again |
| 1.7 | Turn PC Bluetooth off, then on | App shows disconnected, then can connect again |
| 1.8 | Close the app fully, open it again, Connect | Works without pairing again |

**Done when:** all lines pass. Write into Notes which pairing order worked and anything odd about reconnecting.

---

## Phase 2 — Move the pointer

**Goal:** sliding a finger moves the pointer smoothly and accurately.

**Build**
- `GestureEngine` rules G1, G5, G6, G12, G13 with unit tests.
- `TouchpadView`: full screen, portrait locked, screen kept on, immersive mode, edge gestures excluded, dark background, centre line drawn. The click strip is drawn but not active yet.
- A small top bar with a connection dot and an exit/settings button. Touches on it are not mouse input.
- Pointer speed setting (saved), with mild acceleration: slow fingers give fine control, fast fingers cover distance.
- Reports sent off the touch thread.

**Automated tests:** unit tests for the rules above, plus view tests for region positions and cancel.

**Phone checklist**
| # | Do this | Expect |
|---|---|---|
| 2.1 | Slide one finger around | Pointer follows smoothly, no lag or stutter |
| 2.2 | Lift, then touch somewhere else | Pointer does not jump |
| 2.3 | Move slowly onto a window's close button | You can land on it |
| 2.4 | Swipe fast | One or two swipes cross the whole PC screen |
| 2.5 | Tap the move area 10 times | Test page counts stay at 0 |
| 2.6 | Swipe in from the left and right screen edges | Pointer moves. Android "back" does not fire |
| 2.7 | Leave the phone untouched for 2 minutes | Screen stays on |
| 2.8 | Rotate the phone | Layout stays portrait |
| 2.9 | Use it for 2 minutes | No disconnect, no freeze |

**Done when:** all lines pass and the person is happy with the default speed.

---

## Phase 3 — Click areas

**Goal:** the two highlighted areas click instantly, and drag works.

**Build**
- Rules G2, G3, G4, G7, G14, G15 with unit tests.
- Click areas light up while pressed.
- A short vibration on press, with a setting to turn it off.

**Automated tests:** unit tests for the rules above, plus view tests for two fingers down at once.

**Phone checklist**
| # | Do this | Expect |
|---|---|---|
| 3.1 | Tap the left area 10 times | 10 left clicks on the test page, 0 right |
| 3.2 | Tap the right area 10 times | 10 right clicks |
| 3.3 | Double tap the left area on a desktop icon | It opens |
| 3.4 | Hold the left area, move another finger, then lift | The test page box (or a window) drags, then drops |
| 3.5 | Hold the left area and drag over text | Text is selected |
| 3.6 | Press each area | It lights up and the phone vibrates briefly |
| 3.7 | Hold the left area, then press Home on the phone | The button is released on the PC, nothing stays stuck |
| 3.8 | Look only at the PC and left click 10 times | At least 9 land. If not, make the strip taller |

**Done when:** all lines pass.

---

## Phase 4 — Two-finger scroll

**Goal:** two fingers on the right half scroll like a mouse wheel.

**Build**
- Rules G8, G9, G10, G11, G16 with unit tests.
- Scroll speed setting and a reverse-direction setting.

**Automated tests:** unit tests for the rules above, including the carried remainder and the lifted-finger case.

**Phone checklist**
| # | Do this | Expect |
|---|---|---|
| 4.1 | Two fingers on the right half, slide up, then down | Page scrolls up, then down |
| 4.2 | Watch the pointer while scrolling | It does not move |
| 4.3 | Scroll slowly, then fast | Slow gives one step at a time. Fast gives a long scroll |
| 4.4 | Lift one of the two fingers | Scrolling stops, pointer does not jump |
| 4.5 | Two fingers on the left half, slide | No scroll |
| 4.6 | One finger on the right half, slide | Pointer moves, no scroll |
| 4.7 | Scroll for 20 seconds, then read the test page | Right click count is still 0 |
| 4.8 | Turn on "reverse scroll" | Direction flips |

**Done when:** all lines pass.

---

## Phase 5 — Reliability and settings

**Goal:** it keeps working through everyday interruptions, without pairing again.

**Build**
- Connect to the last PC automatically when the app opens or returns.
- Handle: Bluetooth turned off, permission removed, PC asleep or out of range, app sent to the background and back, phone locked, an incoming call.
- Settings screen: pointer speed, scroll speed, reverse scroll, vibration, click strip height. All saved.
- First-run help: pairing in three steps.
- The log keeps the last few hundred lines.

**Automated tests:** connection state tests for each interruption, and settings save/load.

**Phone checklist**
| # | Do this | Expect |
|---|---|---|
| 5.1 | Open the app near the PC | Connects by itself within about 10 seconds |
| 5.2 | Press Home, wait 30 seconds, return | Works again within about 5 seconds |
| 5.3 | Lock the phone, then unlock | Works again |
| 5.4 | Turn phone Bluetooth off, then on | App explains, then reconnects |
| 5.5 | Put the PC to sleep, then wake it | Reconnects by itself or with one tap |
| 5.6 | Restart the phone, open the app | Connects without pairing again |
| 5.7 | Restart the PC | Connects without pairing again |
| 5.8 | Change each setting, then restart the app | Each change works at once and is still there |
| 5.9 | Remove the Bluetooth permission in Android settings, open the app | App explains and offers a fix. No crash |

**Done when:** all lines pass.

---

## Phase 6 — Final acceptance test

**Goal:** prove the finished app works from a clean start.

**Build**
- Fixes only. No new features.
- A short `README.md`: install, pair, use, and what to do when it will not connect.
- The final APK, with its full path given to the person.

**Automated tests:** the whole unit and view test suite passes, and Android lint reports no errors.

**Acceptance run**, in one sitting:
1. Uninstall the app. Remove the pairing on both the phone and the PC.
2. Install the final APK. Follow only the README. Target: connected in under 3 minutes.
3. Run every checklist line from Phases 1 to 5 again.
4. Use it for 15 minutes of normal work: browsing, opening files, dragging windows, scrolling a long page, right-click menus. Write down:
   - disconnects (target 0)
   - stuck buttons (target 0)
   - wrong or missed clicks (target 2 or fewer)
   - battery used

**Done when:** everything passes, or the person accepts the remaining issues, which are listed in the Status table.
