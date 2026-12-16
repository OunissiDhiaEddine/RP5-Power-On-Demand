<p align="center">
  <img src="docs/logo.png" width="140" alt="RP5 POD logo">
</p>

<h1 align="center">RP5 POD: Power On Demand</h1>

<p align="center">
  <b>Automatic per-app performance mode, fan mode and CPU/GPU clocks for the Retroid Pocket 5.</b><br>
  No overlay · no root · no background polling · ~50 KB
</p>

<p align="center">
  <img src="docs/screenshots/main.png" width="820" alt="RP5 POD main screen">
</p>

---

## Why

On the RP5 you probably change the **performance mode** and **fan** from the Android dropdown every time you
switch apps: *Standard + fan off* for YouTube and the launcher, *High Performance + Smart fan* for DroidDeck,
something in between for your emulators…

**RP5 POD does it for you.** Give an app a profile once. Every time that app comes to the front, whether you open it
or go back to it, its profile is applied. Apps without a profile change nothing: whatever was last applied stays.

## Features

- **Starts with the system.** Set it up once; after every shutdown or reboot it's running again on its own.
  You never need to open the app.
- **Per-app profiles**: performance mode, fan mode, custom fan speed, CPU max clock per cluster, GPU max clock.
- **Apps without a profile are left alone.** No changes, the last profile stays.
  An optional *Default profile* exists if you ever want one, but it's **off** by default.
- **No overlay.** Nothing is ever drawn on screen. Keep using the Android dropdown exactly as before; anything you
  change there manually stays until you switch apps.
- **No root / Magisk needed.** It uses the system helper (`PServerBinder`) that Retroid ships in its firmware.
- **Zero performance impact.** There's no polling, no foreground service and no notification. Android wakes the app only when
  a different app comes to the front; it applies the profile in a fraction of a second and goes back to sleep.
- **Only writes what changed.** If the mode and fan are already right, nothing is written.
- **Stock clocks always come back.** CPU/GPU limits are saved before they're changed and restored when
  another profile is applied, when you pause POD, or if the service stops.
- **"Copy what's set in the dropdown right now"**: set things up the usual way, then save them as a profile with one tap.
- **Quick Settings tile** to pause/resume automatic switching from the dropdown.
- **Gamepad friendly**: everything can be reached with the D-pad, and focused items are outlined.
- **Tiny**: ~50 KB APK, plain Java, zero libraries.

## Screenshots

<table>
  <tr>
    <td><img src="docs/screenshots/profile-clocks.png" alt="Profile with CPU and GPU clock limits"></td>
    <td><img src="docs/screenshots/profile-custom-fan.png" alt="Profile with custom fan speed"></td>
  </tr>
  <tr>
    <td align="center">Performance mode, fan and per-cluster CPU / GPU limits</td>
    <td align="center">Custom fan speed (High Performance) and actions</td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/app-picker.png" alt="App picker"></td>
    <td><img src="docs/screenshots/main.png" alt="Main screen"></td>
  </tr>
  <tr>
    <td align="center">Pick any installed app, including your home-screen launcher</td>
    <td align="center">Status, on/off switch and your app profiles</td>
  </tr>
</table>

<sub>Screenshots were taken on an Android emulator at the RP5's 1920×1080 resolution, using the RP5's Snapdragon 865
clock tables, so the app list shows the emulator's stock apps. On your device it lists your own apps.</sub>

## What you can set per app

| Setting | Options |
| --- | --- |
| **Performance mode** | Standard · Performance · High Performance · *don't change* |
| **Fan** | Standard: Off, Silent · Performance: Silent, Smart, Sport · High Performance: Silent, Smart, Sport, **Custom** · or *don't change* |
| **Custom fan speed** | 0–100 % in 5 % steps (100 % = Retroid's own maximum) |
| **CPU max clock** | Little cores (CPU 0-3), Big cores (CPU 4-6) and Prime core (CPU 7), each set to any frequency the chip offers or *Stock* |
| **GPU max clock** | Any Adreno 650 step (305–587 MHz) or *Stock* |
| **Keep enforced** | Optional. Re-checks the clock limits every 15 s while that app is open, for firmware that pushes them back. Off by default, and while off there is no background work. |

Example setup:

| App | Profile |
| --- | --- |
| DroidDeck | High Performance · Smart fan |
| PS2 / GameCube emulator | High Performance · Sport fan |
| Retro emulators | Performance · Silent fan · Big cores at 1958 MHz (cooler, longer battery) |
| Launcher, YouTube | Standard · fan Off |

## Install

1. **Download** `RP5-POD.apk` from the latest [Release](../../releases), or from the latest
   [Actions build](../../actions) (open a run → *Artifacts*). Install it on the RP5.
2. **Open RP5 POD** and tap **Turn on app watcher (one tap)**.
   <details><summary>Doing it manually instead</summary>

   Settings → Accessibility → Downloaded apps → **RP5 POD – app watcher** → On.
   If Android says it's a *restricted setting*: Settings → Apps → RP5 POD → ⋮ (top right) →
   **Allow restricted settings**, then try again.
   </details>
3. Tap **+ Add app**, pick an app, choose its settings and tap **Save**. **Test now** applies the profile
   immediately so you can check it in the dropdown.
4. *(Optional)* Pull down the dropdown → edit tiles → drag the **RP5 POD** tile in. Tap it to pause or resume
   automatic switching.

## How it works

```
app comes to the front
        │  (Android accessibility event "window state changed"; nothing else is subscribed)
        ▼
WatcherService ── ignores the notification shade, keyboards, dialogs,
        │         permission prompts, share sheet and RP5 POD itself
        ▼  (300 ms debounce: quick hops only apply the last app)
Applier, on one low-priority background thread
        1. app has no profile?  → do nothing, the last profile stays
        2. put back stock CPU/GPU limits changed by the previous profile
        3. performance_mode differs? → write it, wait for the firmware to settle
        4. fan_mode / fan_speed differ? → write them
        5. apply this profile's CPU/GPU limits (stock values saved first)
        6. one check 2.5 s later: re-write anything the firmware put back
        ▼
PServer ── Retroid's PServerBinder runs the short shell command
```

### Retroid firmware keys

```
performance_mode   0 = Standard, 1 = Performance, 2 = High Performance
fan_mode           0 = Off, 1 = Silent, 4 = Smart, 5 = Sport, 6 = Custom
fan_speed          custom fan speed (Retroid's max = 35000)

/sys/devices/system/cpu/cpufreq/policy{0,4,7}/scaling_max_freq   (+ scaling_min_freq if a cap is below it)
/sys/class/kgsl/kgsl-3d0/max_pwrlevel                            (+ min_pwrlevel if a cap is below it)
```

### Permissions and privacy

| What | Why |
| --- | --- |
| Accessibility service | Only to learn which app is in front. It subscribes to *window state changed* events only, with `canRetrieveWindowContent="false"`, so it can't read anything on screen. |
| List installed apps | So the app picker can show your apps. |
| Run at startup | Boot safety net that makes sure the app watcher is still on (see FAQ). |
| Internet | **Not requested.** Nothing leaves the device. |

## FAQ

**Do I have to open the app after a reboot?**
No. Android starts the app watcher by itself at every boot. As a safety net, RP5 POD also checks at startup
that the watcher is still on, and switches it back on if Android dropped it (for example after a crash).
It never overrides you turning it off yourself.

**Will it fight me when I change things in the dropdown?**
No. Profiles apply only when the app in front changes. A manual change stays until you switch apps.

**What happens with apps I didn't set up?**
Nothing. The last applied profile stays. If you'd rather have a fallback, turn on the **Default profile**.

**Does it drain battery?**
No. It doesn't poll, run a foreground service or post a notification. It runs once per app switch.
The only optional periodic work is *Keep enforced*, a plain file read every 15 s while that one app is open.

**What if I pick a clock that's too low?**
The kernel's thermal protection is never touched. Stock clocks come back as soon as another profile is applied,
when you pause POD, or when the service stops. A reboot resets them too.

**The status says "Retroid system helper not found".**
Your firmware doesn't have `PServerBinder` (or an update removed it), so the app can't change anything.
Please open an issue with your firmware version.

## Building

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/`. GitHub Actions builds every push to `main`.

**Releasing:** bump `versionCode` and `versionName` in `app/build.gradle` and push to `main`. If there's no
Release for that version yet, Actions tags the commit `v<versionName>` and publishes a GitHub Release with
`RP5-POD.apk` attached.

The signing key in `signing/` is **public on purpose**, so any build of this repo can update an existing install
without uninstalling it (and losing your profiles). If you fork this and distribute your own builds, use your own
private key.

<details><summary>Taking screenshots on an emulator</summary>

Debug builds have a screenshot mode that pretends the Retroid helper is present and uses the RP5's SD865 clock
tables: `adb shell setprop debug.rp5pod.demo 1`. Release builds strip it out completely.
</details>

## Compatibility

Made for the **Retroid Pocket 5** (Snapdragon 865, Android 13). It may also work on other Retroid/AYN devices whose
firmware has `PServerBinder` and the same keys, but that's untested. A firmware update could rename the keys or
remove the helper; if that happens the app shows a red status line instead of doing anything unexpected.

## Credits

The firmware keys and the `PServerBinder` protocol were learned from these open-source projects:
[Pulse](https://github.com/keiretrogaming/pulse), [ClusterTune](https://github.com/AurelioB/ClusterTune),
[nova-dock](https://github.com/bseleng/nova-dock) and [Calibrate-SoC](https://github.com/mayusi/Calibrate-SoC).
No code was copied from them.

## License

[MIT](LICENSE)
