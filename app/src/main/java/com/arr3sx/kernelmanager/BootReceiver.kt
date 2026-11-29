package com.arr3sx.kernelmanager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.arr3sx.kernelmanager.data.BootConfig
import com.arr3sx.kernelmanager.data.KernelRepository
import com.arr3sx.kernelmanager.data.ThermalMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reapplies saved kernel settings after device boot when "Apply on boot" is enabled. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val saved = BootConfig.load(context)
        if (!saved.applyOnBoot) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                KernelRepository.applyNode("profile", saved.profileId.toString())
                KernelRepository.applyNode("oc_enable", if (saved.ocEnabled) "1" else "0")
                KernelRepository.applyNode("ocp_guard", if (saved.ocpGuard) "1" else "0")
                KernelRepository.applyThermalMode(
                    ThermalMode.fromId(saved.thermalModeId),
                    saved.thermalLimitC,
                )
                if (saved.gpuMaxKhz >= 0) {
                    KernelRepository.applyGpuMaxLock(saved.gpuMaxKhz)
                }
                if (saved.ioScheduler.isNotBlank()) {
                    KernelRepository.applyIoScheduler(saved.ioScheduler)
                }
                if (saved.tcpCongestion.isNotBlank()) {
                    KernelRepository.applyTcpCongestion(saved.tcpCongestion)
                }
                if (saved.swappiness in 0..200) {
                    KernelRepository.applySwappiness(saved.swappiness)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
