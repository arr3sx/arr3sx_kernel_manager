package com.arr3sx.kernelmanager.data

import android.content.Context

data class SavedSettings(
    val applyOnBoot: Boolean = false,
    val profileId: Int = PerformanceProfile.PERFORMANCE.id,
    val ocEnabled: Boolean = true,
    val ocpGuard: Boolean = true,
    val thermalModeId: Int = ThermalMode.STOCK.id,
    val thermalLimitC: Int = 85,
    val gpuMaxKhz: Int = 0,
    val ioScheduler: String = "",
    val tcpCongestion: String = "",
    val swappiness: Int = -1,
)

object BootConfig {
    private const val FILE = "arr3sx_boot_config"

    fun load(context: Context): SavedSettings {
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return SavedSettings(
            applyOnBoot = sp.getBoolean("apply_on_boot", false),
            profileId = sp.getInt("profile_id", PerformanceProfile.PERFORMANCE.id),
            ocEnabled = sp.getBoolean("oc_enable", true),
            ocpGuard = sp.getBoolean("ocp_guard", true),
            thermalModeId = sp.getInt("thermal_mode", ThermalMode.STOCK.id),
            thermalLimitC = sp.getInt("thermal_limit_c", 85),
            gpuMaxKhz = sp.getInt("gpu_max_khz", 0),
            ioScheduler = sp.getString("io_scheduler", "").orEmpty(),
            tcpCongestion = sp.getString("tcp_congestion", "").orEmpty(),
            swappiness = sp.getInt("swappiness", -1),
        )
    }

    fun update(context: Context, transform: (SavedSettings) -> SavedSettings) {
        val next = transform(load(context))
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("apply_on_boot", next.applyOnBoot)
            .putInt("profile_id", next.profileId)
            .putBoolean("oc_enable", next.ocEnabled)
            .putBoolean("ocp_guard", next.ocpGuard)
            .putInt("thermal_mode", next.thermalModeId)
            .putInt("thermal_limit_c", next.thermalLimitC)
            .putInt("gpu_max_khz", next.gpuMaxKhz)
            .putString("io_scheduler", next.ioScheduler)
            .putString("tcp_congestion", next.tcpCongestion)
            .putInt("swappiness", next.swappiness)
            .apply()
    }
}
