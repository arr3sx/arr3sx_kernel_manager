# arr3sx Kernel Manager

A lightweight, root-powered Android kernel manager built with a **Material 3 Expressive** interface. Designed first for `arr3sx_kernel` (Exynos 9810 / SM-N770F) and architected around a clean `/sys/kernel/arr3sx/` sysfs ABI so any custom kernel implementing the hooks is supported automatically.

## Features

- **Material 3 Expressive UI**: Tonal dark surfaces, bento telemetry tiles, dynamic temperature coloring, shape-morphing pill selectors, and ripple feedback.
- **Live Telemetry**: Real-time Big/Little cluster clocks, online CPU mask, effective policy max, SoC temperature, and BUCK2 OCP guard counters.
- **Performance States**: One-tap switching between `Balanced`, `Performance`, `Extreme`, and `Battery` profiles.
- **Overclock & OCP Guard**: Runtime toggle for big-cluster overclocking and dynamic BUCK2 OCP step-down protection.
- **3-Mode Thermal Protection**:
  1. **Stock**: Unmodified vendor thermal protection.
  2. **Custom**: User-selectable throttle temperature (`55°C – 110°C`) applied live to CPU/GPU thermal zones.
  3. **Full Off**: Bypasses software CPU/GPU/hotplug throttling and software critical shutdown trips (hardware silicon fuses remain in hardware).
- **Frequency Locking**: Dynamically reads available cluster frequencies from sysfs and locks Big/Little clusters with safe multi-core hotplug coordination.

## Kernel Hook ABI (`/sys/kernel/arr3sx/`)

Any kernel exposing the following sysfs nodes under `/sys/kernel/arr3sx/` is compatible:

| Node | Mode | Description |
| :--- | :--- | :--- |
| `version` | RO | Kernel name and ABI version (e.g. `arr3sx_kernel 1.0`) |
| `status` | RO | Key-value live status (`kernel`, `version`, `profile`, `oc_enable`, `freq_lock_big`, `freq_lock_lit`, `thermal_mode`, `thermal_limit_c`, `ocp_guard`, `ocp_limit`, `ocp_events`, `big_cur_khz`, `lit_cur_khz`) |
| `profile` | RW | `0` (Balanced), `1` (Performance), `2` (Extreme), `3` (Battery) |
| `oc_enable` | RW | `0` (Stock cap) / `1` (Overclock enabled) |
| `freq_lock_big` | RW | Target kHz to lock Big cluster, or `0` for dynamic scaling |
| `freq_lock_lit` | RW | Target kHz to lock Little cluster, or `0` for dynamic scaling |
| `thermal_mode` | RW | `0` (Stock), `1` (Custom limit), `2` (Full software bypass) |
| `thermal_limit_c` | RW | Custom throttle limit in °C (`55..110`) |
| `ocp_guard` | RW | `0` / `1` toggle for dynamic PMIC OCP guard |

## Building

Requires JDK 11+, Android Build-Tools (`aapt2`, `d8`, `zipalign`, `apksigner`), and an `android.jar` (API 33+).

```bash
# Optional: point to an existing android.jar
export ANDROID_JAR=/path/to/android-33/android.jar
./build_apk.sh
```

Output: `arr3sx_kernel_manager.apk` (signed with a local debug keystore).
