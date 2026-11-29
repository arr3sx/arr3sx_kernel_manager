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
)

object KernelRepository {

    const val SYS_ROOT = "/sys/kernel/arr3sx"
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
        if (raw.isBlank()) return@withContext null

        val map = buildMap {
            raw.lineSequence().forEach { line ->
                val eq = line.indexOf('=')
                if (eq > 0) put(line.substring(0, eq).trim(), line.substring(eq + 1).trim())
            }
        }
        if (map.isEmpty()) return@withContext null

        val tempRaw = RootShell.readNode("/sys/class/thermal/thermal_zone0/temp")
        val onlineRaw = RootShell.readNode("/sys/devices/system/cpu/online")
        val maxBigRaw = RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_max_freq")

        val bypassFallback = if ((map["thermal_bypass"]?.toIntOrNull() ?: 0) == 1) 2 else 0
        val tModeId = map["thermal_mode"]?.toIntOrNull() ?: bypassFallback

        KernelStatus(
            kernelName = map["kernel"].orEmpty().ifBlank { "arr3sx_kernel" },
            version = map["version"].orEmpty(),
            profile = PerformanceProfile.fromId(map["profile"]?.toIntOrNull() ?: 1),
            ocEnabled = (map["oc_enable"]?.toIntOrNull() ?: 1) == 1,
            ocpGuard = (map["ocp_guard"]?.toIntOrNull() ?: 1) == 1,
            ocpEvents = map["ocp_events"]?.toIntOrNull() ?: 0,
            bigCurKhz = map["big_cur_khz"]?.toIntOrNull() ?: 0,
            litCurKhz = map["lit_cur_khz"]?.toIntOrNull() ?: 0,
            bigMaxKhz = maxBigRaw.toIntOrNull() ?: 0,
            bigLockKhz = map["freq_lock_big"]?.toIntOrNull() ?: 0,
            litLockKhz = map["freq_lock_lit"]?.toIntOrNull() ?: 0,
            thermalMode = ThermalMode.fromId(tModeId),
            thermalLimitC = (map["thermal_limit_c"]?.toIntOrNull() ?: 85)
                .coerceIn(THERMAL_MIN_C, THERMAL_MAX_C),
            tempC = (tempRaw.toIntOrNull() ?: 0) / 1000f,
            onlineCpus = onlineRaw.ifBlank { "—" },
        )
    }

    suspend fun loadFrequencies(): Pair<List<Int>, List<Int>> = withContext(Dispatchers.IO) {
        val big = parseFreqList(
            RootShell.readNode("/sys/devices/system/cpu/cpu4/cpufreq/scaling_available_frequencies")
        ) ?: defaultBigFreqs
        val lit = parseFreqList(
            RootShell.readNode("/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies")
        ) ?: defaultLitFreqs
        big to lit
    }

    private fun parseFreqList(raw: String): List<Int>? {
        val values = raw.trim().split(Regex("\\s+"))
            .mapNotNull { it.toIntOrNull() }
            .filter { it > 0 }
            .sortedDescending()
        return if (values.isEmpty()) null else listOf(0) + values
    }

    suspend fun applyNode(node: String, value: String): Boolean = withContext(Dispatchers.IO) {
        RootShell.writeNode("$SYS_ROOT/$node", value)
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
