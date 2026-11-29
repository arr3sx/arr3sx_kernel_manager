# arr3sx Kernel Manager

Rooted Android kernel manager built with **Kotlin**, **Jetpack Compose**, and **Material 3 Expressive**, designed for [arr3sx_kernel_sm-n770f](https://github.com/arr3sx/arr3sx_kernel_sm-n770f) with automatic fallback to standard Linux sysfs nodes on other rooted devices.

---

## Features

- **Material 3 Expressive UI**
  - Dynamic light and dark color schemes (`dynamicLightColorScheme` / `dynamicDarkColorScheme`) on Android 12+, with System / Light / Dark override.
  - Edge-to-edge layout (`enableEdgeToEdge()`), `LargeTopAppBar`, `NavigationBar`, tonal `surfaceContainer` hierarchy, and spring-based animations.
- **Live Telemetry**
  - Big cluster frequency hero card with a 30-second live sparkline graph.
  - Little cluster clock, CPU temperature (with thermal state), Mali-G72 GPU clock & load, battery percentage / temperature / current, online CPU indices, and BUCK2 OCP guard status & event count.
- **Kernel Controls**
  - **Performance profiles:** Balanced, Performance, Extreme, Battery.
  - **Overclock & OCP guard:** Runtime `oc_enable` and `ocp_guard` toggles.
  - **Frequency locks:** Big cluster (with safe hotplug core handling), Little cluster, and Mali GPU max frequency cap (`dvfs_max_lock`).
  - **Thermal protection:** Stock, Custom throttle target (`55–110 °C`), and Full off (with confirmation dialog).
  - **System & I/O:** I/O scheduler, TCP congestion control (e.g. `bbr`), and VM swappiness (`0–200`).
  - **Battery & charging:** Charge bypass (`batt_slate_mode`), USB fast charge (`batt_high_current_usb`), and charge current limit (`10–100%` via `siop_level`).
  - **Display & bus boost:** High Brightness Mode (HBM via `/sys/class/lcd/panel/lux`), MIF memory bus boost (`1352 MHz`), and Camera ISP devfreq boost (`690 MHz`).
- **Automation & Shortcuts**
  - **Apply on boot** (`BootReceiver`) to restore saved settings after reboot.
  - **Quick Settings tile** (`ProfileTileService`) to cycle performance profiles from the notification shade.

---

## Building

### Prerequisites
- **JDK 17**
- **Gradle** (or Android Studio)
- **Android SDK** with `platforms;android-35` and `build-tools;35.0.0`

### Build Debug APK
```bash
export ANDROID_HOME=/opt/android-sdk
gradle assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Build Release APK
```bash
export ANDROID_HOME=/opt/android-sdk
gradle assembleRelease
```
Output: `app/build/outputs/apk/release/app-release-unsigned.apk`

### Install via ADB
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
After installing, grant root access to **arr3sx Kernel Manager** in KernelSU / BakaSU / Magisk.
