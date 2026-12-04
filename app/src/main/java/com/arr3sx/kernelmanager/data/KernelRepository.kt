package com.arr3sx.kernelmanager.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PerformanceProfile(val id: Int, val label: String) {
    BALANCED(0, "Balanced"),
    PERFORMANCE(1, "Performance"),
    EXTREME(2, "Extreme"),
    BATTERY(3, "Battery");

    companion object {
        fun fromId(id: Int): PerformanceProfile = entries.firstOrNull { it.id == id } ?: PERFORMANCE
    }
}

enum class ThermalMode(val id: Int, val label: String) {
    STOCK(0, "Stock"),
    CUSTOM(1, "Custom"),
    FULL_OFF(2, "Full off");

    companion object {
        fun fromId(id: Int): ThermalMode = entries.firstOrNull { it.id == id } ?: STOCK
    }
}

data class KernelStatus(
    val hasArr3sxHook: Boolean = false,
    val kernelName: String = "arr3sx_kernel",
    val version: String = "",
    val profile: PerformanceProfile = PerformanceProfile.PERFORMANCE,
    val ocEnabled: Boolean = true,
    val ocpGuard: Boolean = true,
    val ocpEvents: Int = 0,
    val bigCurKhz: Int = 0,
    val litCurKhz: Int = 0,
    val bigMaxKhz: Int = 0,
    val bigLockKhz: Int = 0,
    val litLockKhz: Int = 0,
    val thermalMode: ThermalMode = ThermalMode.STOCK,
    val thermalLimitC: Int = 85,
    val tempC: Float = 0f,
    val onlineCpus: String = "—",
    // GPU (Mali-G72)
    val gpuCurKhz: Int = 0,
    val gpuUtilPct: Int = 0,
    val gpuMaxLockKhz: Int = 0,
    // Battery
    val batteryPct: Int = 0,
    val batteryTempC: Float = 0f,
    val batteryCurrentMa: Int = 0,
    val chargeBypass: Boolean = false,
    val usbFastCharge: Boolean = false,
    val chargeCurrentPct: Int = 100,
    // Display & Devfreq Boost
    val hbmEnabled: Boolean = false,
    val mifBoost: Boolean = false,
    val camBoost: Boolean = false,
    // System & I/O
    val ioScheduler: String = "—",
    val tcpCongestion: String = "—",
    val swappiness: Int = 60,
)

data class SystemCapabilities(
    val bigFreqs: List<Int> = KernelRepository.defaultBigFreqs,
    val litFreqs: List<Int> = KernelRepository.defaultLitFreqs,
    val gpuFreqs: List<Int> = listOf(0, 598000, 572000, 546000, 455000, 338000, 299000, 260000),
    val ioSchedulers: List<String> = emptyList(),
    val tcpAlgorithms: List<String> = emptyList(),
)

object KernelRepository {

    const val SYS_ROOT = "/sys/kernel/arr3sx"
    private const val GPU_ROOT = "/sys/devices/platform/17500000.mali"
    private const val BAT_ROOT = "/sys/class/power_supply/battery"
    private const val IO_SCHED = "/sys/block/sda/queue/scheduler"
    private const val TCP_AVAIL = "/proc/sys/net/ipv4/tcp_available_congestion_control"
    private const val TCP_CUR = "/proc/sys/net/ipv4/tcp_congestion_control"
    private const val VM_SWAPPINESS = "/proc/sys/vm/swappiness"
    private const val LCD_LUX = "/sys/class/lcd/panel/lux"
    private const val MIF_MIN = "/sys/class/devfreq/17000010.devfreq_mif/scaling_devfreq_min"
    private const val CAM_MIN = "/sys/class/devfreq/17000050.devfreq_cam/scaling_devfreq_min"

    const val THERMAL_MIN_C = 55
    const val THERMAL_MAX_C = 110

    val defaultBigFreqs = listOf(
        0, 2860000, 2704000, 2652000, 2496000, 2314000, 2106000, 1794000, 1469000, 1066000, 650000
    )
    val defaultLitFreqs = listOf(
        0, 1794000, 1690000, 1586000, 1456000, 1248000, 1053000, 832000, 455000
    )

    suspend fun readStatus(): KernelStatus? = withContext(Dispatchers.IO) {
        val raw = RootShell.readNode("$SYS_ROOT/status")
        val map = buildMap {
            raw.lineSequence().forEach { line ->
                val eq = line.indexOf('=')
                if (eq > 0) put(line.substring(0, eq).trim(), line.substring(eq + 1).trim())
            }
        }
        val hasHook = map.isNotEmpty()

        val tempRaw = RootShell.readNode("/sys/class/thermal/thermal_zone0/temp")
        val onlineRaw = RootShell.readNode("/sys/devices/system/cpu/online")
        val maxBigRaw = RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq")

        // If neither hook nor root sysfs is readable, report disconnected.
        if (!hasHook && onlineRaw.isBlank() && tempRaw.isBlank()) return@withContext null

        val bigCur = map["big_cur_khz"]?.toIntOrNull()
            ?: RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_cur_freq").toIntOrNull()
            ?: 0
        val litCur = map["lit_cur_khz"]?.toIntOrNull()
            ?: RootShell.readNode("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq").toIntOrNull()
            ?: 0

        val gpuClock = RootShell.readNode("$GPU_ROOT/clock").toIntOrNull() ?: 0
        val gpuUtil = RootShell.readNode("$GPU_ROOT/utilization").toIntOrNull() ?: 0
        val gpuMaxLockRaw = RootShell.readNode("$GPU_ROOT/dvfs_max_lock").trim()
        val gpuMaxLock = gpuMaxLockRaw
            .substringBefore('/')
            .trim()
            .toIntOrNull()
            ?.takeIf { it > 0 } ?: 0

        val batPct = RootShell.readNode("$BAT_ROOT/capacity").toIntOrNull() ?: 0
        val batTemp = (RootShell.readNode("$BAT_ROOT/temp").toIntOrNull() ?: 0) / 10f
        val batCur = RootShell.readNode("$BAT_ROOT/current_now").toIntOrNull() ?: 0
        val chargeBypass = (RootShell.readNode("$BAT_ROOT/batt_slate_mode").toIntOrNull() ?: 0) == 1
        val usbFast = (RootShell.readNode("$BAT_ROOT/batt_high_current_usb").toIntOrNull() ?: 0) == 1
        val siop = (RootShell.readNode("$BAT_ROOT/siop_level").toIntOrNull() ?: 100).coerceIn(10, 100)
        val hbm = (RootShell.readNode(LCD_LUX).toIntOrNull() ?: -1) >= 20000
        val mifBoost = (RootShell.readNode(MIF_MIN).toIntOrNull() ?: 0) >= 1352000
        val camBoost = (RootShell.readNode(CAM_MIN).toIntOrNull() ?: 0) >= 660000

        val ioRaw = RootShell.readNode(IO_SCHED)
        val ioCur = Regex("\\[([^\\]]+)]").find(ioRaw)?.groupValues?.getOrNull(1) ?: "—"
        val tcpCur = RootShell.readNode(TCP_CUR).ifBlank { "—" }
        val swappiness = RootShell.readNode(VM_SWAPPINESS).toIntOrNull() ?: 60

        val bypassFallback = if ((map["thermal_bypass"]?.toIntOrNull() ?: 0) == 1) 2 else 0
        val tModeId = map["thermal_mode"]?.toIntOrNull() ?: bypassFallback

        KernelStatus(
            hasArr3sxHook = hasHook,
            kernelName = map["kernel"].orEmpty().ifBlank { if (hasHook) "arr3sx_kernel" else "Generic Linux" },
            version = map["version"].orEmpty(),
            profile = PerformanceProfile.fromId(map["profile"]?.toIntOrNull() ?: 1),
            ocEnabled = (map["oc_enable"]?.toIntOrNull() ?: 1) == 1,
            ocpGuard = (map["ocp_guard"]?.toIntOrNull() ?: 1) == 1,
            ocpEvents = map["ocp_events"]?.toIntOrNull() ?: 0,
            bigCurKhz = bigCur,
            litCurKhz = litCur,
            bigMaxKhz = maxBigRaw.toIntOrNull() ?: 0,
            bigLockKhz = map["freq_lock_big"]?.toIntOrNull() ?: 0,
            litLockKhz = map["freq_lock_lit"]?.toIntOrNull() ?: 0,
            thermalMode = ThermalMode.fromId(tModeId),
            thermalLimitC = (map["thermal_limit_c"]?.toIntOrNull() ?: 85)
                .coerceIn(THERMAL_MIN_C, THERMAL_MAX_C),
            tempC = (tempRaw.toIntOrNull() ?: 0) / 1000f,
            onlineCpus = onlineRaw.ifBlank { "—" },
            gpuCurKhz = gpuClock,
            gpuUtilPct = gpuUtil,
            gpuMaxLockKhz = gpuMaxLock,
            batteryPct = batPct,
            batteryTempC = batTemp,
            batteryCurrentMa = batCur,
            chargeBypass = chargeBypass,
            usbFastCharge = usbFast,
            chargeCurrentPct = siop,
            hbmEnabled = hbm,
            mifBoost = mifBoost,
            camBoost = camBoost,
            ioScheduler = ioCur,
            tcpCongestion = tcpCur,
            swappiness = swappiness,
        )
    }

    suspend fun loadCapabilities(): SystemCapabilities = withContext(Dispatchers.IO) {
        val big = parseFreqList(
            RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_available_frequencies")
        ) ?: defaultBigFreqs
        val lit = parseFreqList(
            RootShell.readNode("/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies")
        ) ?: defaultLitFreqs
        val gpu = parseFreqList(
            RootShell.readNode("$GPU_ROOT/dvfs_table")
        ) ?: listOf(0, 598000, 572000, 546000, 455000, 338000, 299000, 260000)

        val ioRaw = RootShell.readNode(IO_SCHED)
        val ioList = ioRaw.trim().split(Regex("\\s+"))
            .map { it.removePrefix("[").removeSuffix("]") }
            .filter { it.isNotBlank() }

        val tcpList = RootShell.readNode(TCP_AVAIL)
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        SystemCapabilities(
            bigFreqs = big,
            litFreqs = lit,
            gpuFreqs = gpu,
            ioSchedulers = ioList,
            tcpAlgorithms = tcpList,
        )
    }

    private fun parseFreqList(raw: String): List<Int>? {
        val values = raw.trim().split(Regex("\\s+"))
            .mapNotNull { it.toIntOrNull() }
            .filter { it > 0 }
            .distinct()
            .sortedDescending()
        return if (values.isEmpty()) null else listOf(0) + values
    }

    suspend fun applyNode(node: String, value: String): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode("$SYS_ROOT/$node", value)
    }

    suspend fun applyGpuMaxLock(khz: Int): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode("$GPU_ROOT/dvfs_max_lock", khz.toString())
    }

    suspend fun applyIoScheduler(scheduler: String): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode(IO_SCHED, scheduler)
    }

    suspend fun applyTcpCongestion(algorithm: String): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode(TCP_CUR, algorithm)
    }

    suspend fun applySwappiness(value: Int): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode(VM_SWAPPINESS, value.coerceIn(0, 200).toString())
    }

    suspend fun applyChargeBypass(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode("$BAT_ROOT/batt_slate_mode", if (enabled) "1" else "0")
    }

    suspend fun applyUsbFastCharge(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode("$BAT_ROOT/batt_high_current_usb", if (enabled) "1" else "0")
    }

    suspend fun applyChargeCurrentPct(pct: Int): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode("$BAT_ROOT/siop_level", pct.coerceIn(10, 100).toString())
    }

    suspend fun applyHbm(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode(LCD_LUX, if (enabled) "40000" else "-1")
    }

    suspend fun applyMifBoost(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode(MIF_MIN, if (enabled) "1352000" else "421000")
    }

    suspend fun applyCamBoost(enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode(CAM_MIN, if (enabled) "690000" else "590000")
    }

    suspend fun applyFrequencyLock(
        isBig: Boolean,
        khz: Int,
        maxBigKhz: Int,
    ): Boolean = withContext(Dispatchers.IO) {
        if (isBig) {
            applySafeBigCoresForFreq(khz, maxBigKhz)
            RootShell.writeNode("$SYS_ROOT/freq_lock_big", khz.toString())
        } else {
            RootShell.writeNode("$SYS_ROOT/freq_lock_lit", khz.toString())
        }
    }

    private fun applySafeBigCoresForFreq(bigKhz: Int, maxBigKhz: Int) {
        when {
            bigKhz > 2652000 -> {
                RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "5")
                RootShell.writeNode("/sys/power/cpufreq_max_limit", bigKhz.toString())
                RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", bigKhz.toString())
            }
            bigKhz == 2652000 -> {
                RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "6")
                RootShell.writeNode("/sys/power/cpufreq_max_limit", "2652000")
                RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", "2652000")
            }
            bigKhz == 2496000 -> {
                RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "7")
                RootShell.writeNode("/sys/power/cpufreq_max_limit", "2496000")
                RootShell.writeNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq", "2496000")
            }
            else -> {
                RootShell.writeNode("/sys/power/cpuhotplug/max_online_cpu", "8")
                RootShell.writeNode("/sys/power/cpufreq_max_limit", "-1")
                RootShell.writeNode(
                    "/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq",
                    maxBigKhz.coerceAtLeast(2860000).toString()
                )
            }
        }
    }

    suspend fun applyThermalMode(mode: ThermalMode, limitC: Int): Boolean = withContext(Dispatchers.IO) {
        val clamped = limitC.coerceIn(THERMAL_MIN_C, THERMAL_MAX_C)
        when (mode) {
            ThermalMode.STOCK -> {
                for (z in 0..2) {
                    RootShell.writeNode("/sys/class/thermal/thermal_zone$z/trip_point_1_temp", "60000")
                    RootShell.writeNode("/sys/class/thermal/thermal_zone$z/trip_point_2_temp", "83000")
                }
                RootShell.writeNode("$SYS_ROOT/thermal_mode", "0")
            }
            ThermalMode.CUSTOM -> {
                val swOnMc = (clamped - 15).coerceAtLeast(45) * 1000
                val ctrlMc = clamped * 1000
                RootShell.writeNode("$SYS_ROOT/thermal_limit_c", clamped.toString())
                val ok = RootShell.writeNode("$SYS_ROOT/thermal_mode", "1")
                for (z in 0..2) {
                    RootShell.writeNode("/sys/class/thermal/thermal_zone$z/trip_point_1_temp", swOnMc.toString())
                    RootShell.writeNode("/sys/class/thermal/thermal_zone$z/trip_point_2_temp", ctrlMc.toString())
                }
                ok
            }
            ThermalMode.FULL_OFF -> {
                RootShell.writeNode("$SYS_ROOT/thermal_mode", "2")
            }
        }
    }
}
