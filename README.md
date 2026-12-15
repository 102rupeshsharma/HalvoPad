<div align="center">

# Halvopad

**Turn your Android phone into a Bluetooth mouse for your PC.**<br>
Nothing to install on the PC. The phone pairs like any Bluetooth mouse.

### [⬇️ Download Halvopad for Android (v1.0.3, 2.8 MB)](download/Halvopad.apk?raw=true)

Android 9 or newer · a PC with Bluetooth (made for Windows 10/11)

<img src="docs/screenshots/touchpad.png" width="230" alt="The touchpad: a move area split down the middle, with LEFT and RIGHT click areas along the bottom">
&nbsp;
<img src="docs/screenshots/connect.png" width="230" alt="The Connect screen: status, pairing steps, paired PCs and the log">
&nbsp;
<img src="docs/screenshots/settings.png" width="230" alt="Settings: pointer speed, scroll speed, reverse scroll, vibration and click strip height">

</div>

---

## Contents

- [What it does](#what-it-does)
- [Download and install](#download-and-install)
- [Pair with your PC (once)](#pair-with-your-pc-once)
- [How to use it](#how-to-use-it)
- [Using Halvopad and ZORIN on one phone](#using-halvopad-and-zorin-on-one-phone)
- [Settings](#settings)
- [When it will not connect](#when-it-will-not-connect)
- [Test page](#test-page)
- [Build from source](#build-from-source)
- [Project layout](#project-layout)

## What it does

The screen is split into two halves, which is where the name comes from (*halves* + *pad*):

```
┌───────────────────┬───────────────────┐
│     MOVE AREA     │     MOVE AREA     │
│                   │                   │
│  one finger moves │  two fingers here │
│    the pointer    │     = scroll      │
│                   │                   │
├───────────────────┼───────────────────┤
│    LEFT CLICK     │    RIGHT CLICK    │
└───────────────────┴───────────────────┘
```

- **Move:** one finger anywhere above the bottom strip. Slow movement is precise, fast movement crosses the screen.
- **Click:** the two areas along the bottom click as soon as you touch them, light up, and give a short vibration.
- **Drag:** hold the left area with one finger and slide another finger.
- **Scroll:** two fingers on the right half, slide up or down.
- **Made to use without looking:** the areas are big and fixed, and the screen stays dark and on.
- **Reconnects by itself** to the last PC when you open the app.

## Download and install

### [⬇️ Download Halvopad.apk (v1.0.3)](download/Halvopad.apk?raw=true)

1. Open this page **on your Android phone** and tap the download link above.
2. When the download finishes, tap the notification (or open **Files → Downloads**) and tap `Halvopad.apk`.
3. If Android asks, allow your browser or Files app to **install unknown apps**, then tap **Install**.

The APK is also in this repository at [`download/Halvopad.apk`](download/Halvopad.apk), so you can copy it to the phone over USB instead. With USB debugging on:

```
adb install -r download/Halvopad.apk
```

**Updating:** install the new APK over the old one; your settings and paired PC stay. If Android says *"App not installed"*, the new APK was built on a different computer: uninstall Halvopad first, then install.

## Pair with your PC (once)

1. Open **Halvopad** and allow **Nearby devices** when asked.
2. Tap the status line at the top to open **Connect**, then tap **Make phone visible**. It shows **● Visible to PCs for 1:59** and counts down.
3. On the PC: **Settings → Bluetooth & devices → Add device → Bluetooth**, and pick **Halvopad**.

The top bar turns green: **Connected to *your PC***. From then on Halvopad connects to that PC by itself whenever it is open.

**Halvopad does not appear in the PC's list?** Windows 11 hides phones from *Add device* unless you change one setting: **Settings → Bluetooth & devices → Devices → Bluetooth devices discovery → Advanced** ([Microsoft: Fix Bluetooth problems](https://support.microsoft.com/en-us/windows/723e092f-03fa-858b-5c80-131ec3fba75c)). Then try *Add device* again.

**Or pair from the phone instead** (no PC list needed):

1. On the PC open **Settings → Bluetooth & devices** and keep that page open. Windows can only be found while it is open.
2. In Halvopad's **Connect** screen tap **Find my PC**. After about 12 seconds your PC appears in the list.
3. Tap **Pair** next to your PC and accept on the phone and on the PC (both show the same number). Halvopad then connects by itself.

> **Paired this phone with the PC before?** Remove the pairing on **both** sides first, then pair again with Halvopad open. Windows reads what a phone can do only while pairing, so a PC paired earlier says *connected* but shows no mouse. On the Connect screen such a PC is marked *paired before Halvopad was ready*, and **Pointer not moving on the PC?** walks you through it.
>
> While Halvopad is open the phone is called **Halvopad** on Bluetooth, so that is the name the PC lists. Your phone gets its own name back when you leave Halvopad (Settings → *Show as "Halvopad" on the PC* turns this off).

## How to use it

| To | Do |
|---|---|
| Move the pointer | Slide one finger anywhere above the bottom strip |
| Left click | Tap the bottom-left area |
| Double click | Tap the bottom-left area twice |
| Right click | Tap the bottom-right area |
| Drag, select text | Hold the bottom-left area with one finger, slide another finger above it, lift to drop |
| Scroll | Two fingers on the right half, slide up or down |
| Open Connect | Tap the status line in the top bar |
| Open Settings | **⚙** in the top bar |
| Close Halvopad | **✕** in the top bar |

Good to know:

- A finger keeps the job of the place it first touched. A finger that starts on the left click area stays a click even if it slides up.
- A tap in the move area does nothing. Clicks come only from the bottom strip.
- When you switch to another app, Android disconnects the mouse, and every held button is released first. When you come back, Halvopad reconnects within a few seconds.

## Using Halvopad and ZORIN on one phone

[ZORIN](https://github.com/102rupeshsharma/Zorin) turns the phone into a Bluetooth gamepad the same way Halvopad turns it into a mouse. Both work, but not at the same time, and a PC knows the phone as only one of them:

| What | Why | What to do |
|---|---|---|
| Only one works at a time | Android lets only one app at a time be a Bluetooth mouse, keyboard or controller | Close ZORIN (swipe it away in recent apps) before using Halvopad. Halvopad retries by itself for a few seconds while ZORIN lets go. If the Connect screen still says another app is using controller mode, tap **Try again**. |
| A PC paired with ZORIN ignores Halvopad's mouse | Windows reads what the phone is only while pairing, and stores one description per phone. A PC paired with ZORIN knows the phone as the ZORIN gamepad | Remove the pairing on the PC and the phone, then pair again with Halvopad open. To go back to ZORIN on that PC, pair again with ZORIN. |
| The PC shows the name "ZORIN" | ZORIN renames the phone while it runs, and the PC stores the name while pairing | Pairing again with Halvopad open fixes it: the PC then shows "Halvopad". |

When ZORIN is installed, Halvopad's Connect screen says so and marks PCs that may have been paired by ZORIN.

## Settings

| Setting | Range | Default | What it changes |
|---|---|---|---|
| Pointer speed | 1–10 | 5 | How far the pointer moves for the same finger movement |
| Scroll speed | 1–10 | 5 | Finger travel per wheel step (24 dp at 5) |
| Reverse scroll direction | on / off | off | Fingers up scrolls up (off) or down (on) |
| Vibrate when a click area is pressed | on / off | on | The short buzz on each press |
| Click strip height | 15–35 % | 22 % | Make it taller if clicks miss when you are not looking. Never shorter than 96 dp |
| Show as "Halvopad" on the PC | on / off | on | While Halvopad is open, the phone's Bluetooth name is Halvopad, so the PC lists it as Halvopad. Its own name comes back when you leave |

Changes are saved at once and apply as soon as you go back to the touchpad.

## When it will not connect

| What you see | What to do |
|---|---|
| **Bluetooth is off** in the top bar | Turn Bluetooth on. Halvopad continues by itself. |
| **No permission** | Tap the status line → **Grant permission**. If Android will not ask again: **Open app settings** → Permissions → Nearby devices → Allow. |
| The PC does not list Halvopad in *Add device* | Windows 11: **Settings → Bluetooth & devices → Devices → Bluetooth devices discovery → Advanced**. A PC that still has the phone paired does not list it either: remove it there first. Or skip the PC's list: Connect screen → **Find my PC**. |
| **Connected** in Halvopad, but the pointer does not move and the PC shows no mouse | The PC was paired with the phone before Halvopad was ready. Connect screen → **Pointer not moving on the PC?**: remove the pairing on the PC and on the phone, then pair again with Halvopad open. |
| The PC lists your phone's name, not Halvopad | Remove the PC's pairing and pair again with Halvopad open (the PC reads the name while pairing). Settings → *Show as "Halvopad" on the PC* must be on. |
| **Not connected** | Tap the status line → under *Paired devices* tap **Connect** next to your PC. |
| The PC was asleep or far away | Wake it. Halvopad keeps trying by itself (after 2, 4, 8, 16, then every 30 seconds) while it is open. |
| You tapped **Disconnect** | Halvopad stops connecting by itself until you tap **Connect** again. |
| Still nothing | Remove the pairing on both the PC and the phone, open Halvopad, and pair again. |
| **Mouse mode supported: NO** on the Connect screen | This phone's maker switched off Bluetooth mouse mode. It cannot work on this phone. |

To report a problem: open **Connect**, tap **Copy** (it copies the log), and paste it into your message.

## Test page

[`tools/mouse-test.html`](tools/mouse-test.html) is one file you open in any PC browser. It counts left, right and double clicks and wheel steps up and down, and has a box to drag and text to select. It also shows how far the pointer ended from where it started after a movement. **Reset** clears everything. Use only Halvopad while counting: the laptop's own touchpad counts too.

## Build from source

Needs Windows with Android Studio installed (it brings Java and the Android SDK).

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug   # build, 182 tests, lint
.\gradlew.bat updateDownload                              # refresh download/Halvopad.apk
```

- The fresh APK is at `app\build\outputs\apk\debug\app-debug.apk`. `updateDownload` copies it to `download\Halvopad.apk`, the file the download link above points to. Commit and push that file to publish a new version.
- `PLAN.md` is the full brief: the gesture rules (G1–G16), the decisions, and the phone checklists for every phase.

| Tests | What they cover |
|---|---|
| Unit tests (146) | Every gesture rule, report encoding, connection states, speed and scroll maths, settings, auto-connect, the Bluetooth name |
| View tests (36, Robolectric) | Real multi-finger touch events into the touchpad, region positions, cancel, every screen starting, renaming on a simulated Bluetooth adapter, PCs paired before Halvopad, Find my PC, ZORIN detection |

## Project layout

| Folder | Holds |
|---|---|
| `app/src/main/java/com/halvopad/app/core/` | The rules, with no Android code: gestures, report encoding, connection states, settings |
| `app/src/main/java/com/halvopad/app/bt/` | `HidMouse`: the phone as a Bluetooth mouse (`BluetoothHidDevice`) |
| `app/src/main/java/com/halvopad/app/ui/` | Touchpad, Connect and Settings screens |
| `app/src/test/` | Unit and view tests |
| `download/` | `Halvopad.apk`, the file the download link points to |
| `tools/` | `mouse-test.html`, the test page for the PC browser |
| `docs/screenshots/` | The pictures at the top of this page |
