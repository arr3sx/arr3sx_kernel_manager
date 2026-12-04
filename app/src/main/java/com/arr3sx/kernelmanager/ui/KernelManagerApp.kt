package com.arr3sx.kernelmanager.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arr3sx.kernelmanager.data.BootConfig
import com.arr3sx.kernelmanager.data.KernelRepository
import com.arr3sx.kernelmanager.data.KernelStatus
import com.arr3sx.kernelmanager.data.PerformanceProfile
import com.arr3sx.kernelmanager.data.SystemCapabilities
import com.arr3sx.kernelmanager.data.ThemeMode
import com.arr3sx.kernelmanager.data.ThermalMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Destination(val label: String, val icon: ImageVector) {
    TELEMETRY("Telemetry", Icons.Rounded.Speed),
    CONTROLS("Controls", Icons.Rounded.Tune),
    SETTINGS("Settings", Icons.Rounded.Palette),
}

private enum class ConnectionState { LOADING, CONNECTED, ERROR }

private enum class PickerType { BIG_LOCK, LIT_LOCK, GPU_LOCK, IO_SCHED, TCP_CONG }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KernelManagerApp(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var currentTab by remember { mutableStateOf(Destination.TELEMETRY) }
    var connectionState by remember { mutableStateOf(ConnectionState.LOADING) }
    var status by remember { mutableStateOf(KernelStatus()) }
    var caps by remember { mutableStateOf(SystemCapabilities()) }
    var applyOnBoot by remember { mutableStateOf(BootConfig.load(context).applyOnBoot) }

    val bigHistory = remember { mutableStateListOf<Float>() }

    var showFullOffDialog by remember { mutableStateOf(false) }
    var activePicker by remember { mutableStateOf<PickerType?>(null) }
    var sliderValue by remember { mutableFloatStateOf(85f) }
    var sliderDragging by remember { mutableStateOf(false) }
    var swapSlider by remember { mutableFloatStateOf(60f) }
    var swapDragging by remember { mutableStateOf(false) }
    var chargeSlider by remember { mutableFloatStateOf(100f) }
    var chargeDragging by remember { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        caps = KernelRepository.loadCapabilities()
    }

    LaunchedEffect(retryNonce) {
        while (true) {
            val latest = KernelRepository.readStatus()
            if (latest != null) {
                status = latest
                connectionState = ConnectionState.CONNECTED
                bigHistory.add((latest.bigCurKhz / 1000f).coerceAtLeast(0f))
                if (bigHistory.size > 30) bigHistory.removeAt(0)
                if (!sliderDragging) sliderValue = latest.thermalLimitC.toFloat()
                if (!swapDragging) swapSlider = latest.swappiness.toFloat()
                if (!chargeDragging) chargeSlider = latest.chargeCurrentPct.toFloat()
            } else {
                connectionState = ConnectionState.ERROR
            }
            delay(1000L)
        }
    }

    fun showFeedback(ok: Boolean, successMessage: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                if (ok) successMessage else "Couldn't apply the change. Check root access."
            )
        }
    }

    fun refreshNow() {
        scope.launch {
            KernelRepository.readStatus()?.let {
                status = it
                connectionState = ConnectionState.CONNECTED
            }
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Kernel manager",
                            style = MaterialTheme.typography.headlineLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = when (connectionState) {
                            ConnectionState.LOADING -> "Checking kernel hooks…"
                            ConnectionState.ERROR -> "Root access required"
                            ConnectionState.CONNECTED -> if (status.hasArr3sxHook) {
                                "${status.kernelName} ${status.version} · ${status.profile.label}"
                            } else {
                                "Generic Linux mode (arr3sx hook not found)"
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Destination.entries.forEach { dest ->
                    NavigationBarItem(
                        selected = currentTab == dest,
                        onClick = { currentTab = dest },
                        icon = { Icon(dest.icon, contentDescription = dest.label) },
                        label = { Text(dest.label) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        AnimatedContent(
            targetState = currentTab,
            transitionSpec = {
                fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) togetherWith
                    fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            },
            label = "tabTransition",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) { tab ->
            when (tab) {
                Destination.TELEMETRY -> TelemetryScreen(
                    connectionState = connectionState,
                    status = status,
                    bigHistory = bigHistory,
                    onRetry = {
                        connectionState = ConnectionState.LOADING
                        retryNonce++
                    },
                )
                Destination.CONTROLS -> ControlsScreen(
                    connected = connectionState == ConnectionState.CONNECTED,
                    hasHook = status.hasArr3sxHook,
                    status = status,
                    caps = caps,
                    sliderValue = sliderValue,
                    swapSlider = swapSlider,
                    onProfileSelect = { profile ->
                        scope.launch {
                            val ok = KernelRepository.applyNode("profile", profile.id.toString())
                            if (ok) BootConfig.update(context) { it.copy(profileId = profile.id) }
                            showFeedback(ok, "${profile.label} profile applied")
                            refreshNow()
                        }
                    },
                    onOcToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyNode("oc_enable", if (on) "1" else "0")
                            if (ok) BootConfig.update(context) { it.copy(ocEnabled = on) }
                            showFeedback(ok, if (on) "Overclock enabled" else "Overclock disabled")
                            refreshNow()
                        }
                    },
                    onOcpToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyNode("ocp_guard", if (on) "1" else "0")
                            if (ok) BootConfig.update(context) { it.copy(ocpGuard = on) }
                            showFeedback(ok, if (on) "OCP guard enabled" else "OCP guard disabled")
                            refreshNow()
                        }
                    },
                    onOpenPicker = { activePicker = it },
                    onThermalSelect = { mode ->
                        if (mode == ThermalMode.FULL_OFF) {
                            showFullOffDialog = true
                        } else {
                            scope.launch {
                                val target = sliderValue.toInt()
                                val ok = KernelRepository.applyThermalMode(mode, target)
                                if (ok) {
                                    BootConfig.update(context) {
                                        it.copy(thermalModeId = mode.id, thermalLimitC = target)
                                    }
                                }
                                val msg = if (mode == ThermalMode.STOCK) {
                                    "Stock thermal protection restored"
                                } else {
                                    "Throttle target set to $target °C"
                                }
                                showFeedback(ok, msg)
                                refreshNow()
                            }
                        }
                    },
                    onSliderChange = { v ->
                        sliderDragging = true
                        sliderValue = v
                    },
                    onSliderCommit = { v ->
                        sliderDragging = false
                        val target = v.toInt().coerceIn(
                            KernelRepository.THERMAL_MIN_C,
                            KernelRepository.THERMAL_MAX_C,
                        )
                        sliderValue = target.toFloat()
                        scope.launch {
                            val ok = KernelRepository.applyThermalMode(ThermalMode.CUSTOM, target)
                            if (ok) {
                                BootConfig.update(context) {
                                    it.copy(thermalModeId = ThermalMode.CUSTOM.id, thermalLimitC = target)
                                }
                            }
                            showFeedback(ok, "Throttle target set to $target °C")
                            refreshNow()
                        }
                    },
                    onSwapChange = { v ->
                        swapDragging = true
                        swapSlider = v
                    },
                    onSwapCommit = { v ->
                        swapDragging = false
                        val target = v.toInt().coerceIn(0, 200)
                        swapSlider = target.toFloat()
                        scope.launch {
                            val ok = KernelRepository.applySwappiness(target)
                            if (ok) BootConfig.update(context) { it.copy(swappiness = target) }
                            showFeedback(ok, "Swappiness set to $target")
                            refreshNow()
                        }
                    },
                    onChargeBypassToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyChargeBypass(on)
                            showFeedback(ok, if (on) "Charging paused (bypass active)" else "Normal charging resumed")
                            refreshNow()
                        }
                    },
                    chargeSlider = chargeSlider,
                    onUsbFastChargeToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyUsbFastCharge(on)
                            showFeedback(ok, if (on) "USB fast charge enabled" else "USB fast charge disabled")
                            refreshNow()
                        }
                    },
                    onChargeSliderChange = { v ->
                        chargeDragging = true
                        chargeSlider = v
                    },
                    onChargeSliderCommit = { v ->
                        chargeDragging = false
                        val target = v.toInt().coerceIn(10, 100)
                        chargeSlider = target.toFloat()
                        scope.launch {
                            val ok = KernelRepository.applyChargeCurrentPct(target)
                            showFeedback(ok, "Charge current limit set to $target%")
                            refreshNow()
                        }
                    },
                    onHbmToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyHbm(on)
                            showFeedback(ok, if (on) "High brightness mode enabled" else "High brightness mode disabled")
                            refreshNow()
                        }
                    },
                    onMifBoostToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyMifBoost(on)
                            showFeedback(ok, if (on) "MIF memory bus boost enabled" else "MIF bus boost disabled")
                            refreshNow()
                        }
                    },
                    onCamBoostToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyCamBoost(on)
                            showFeedback(ok, if (on) "Camera ISP boost enabled" else "Camera ISP boost disabled")
                            refreshNow()
                        }
                    },
                )
                Destination.SETTINGS -> SettingsScreen(
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    applyOnBoot = applyOnBoot,
                    onApplyOnBootChange = { on ->
                        applyOnBoot = on
                        BootConfig.update(context) { it.copy(applyOnBoot = on) }
                        showFeedback(true, if (on) "Apply on boot enabled" else "Apply on boot disabled")
                    },
                )
            }
        }
    }

    if (showFullOffDialog) {
        AlertDialog(
            onDismissRequest = { showFullOffDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Turn off thermal protection?") },
            text = {
                Text(
                    "All software thermal limits and the software critical reboot are bypassed. " +
                        "The hardware may still shut down. Sustained heat can damage the device."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showFullOffDialog = false
                        scope.launch {
                            val ok = KernelRepository.applyThermalMode(ThermalMode.FULL_OFF, 0)
                            if (ok) BootConfig.update(context) { it.copy(thermalModeId = ThermalMode.FULL_OFF.id) }
                            showFeedback(ok, "Thermal protection turned off")
                            refreshNow()
                        }
                    }
                ) {
                    Text("Turn off", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFullOffDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    activePicker?.let { picker ->
        when (picker) {
            PickerType.BIG_LOCK, PickerType.LIT_LOCK, PickerType.GPU_LOCK -> {
                val options = when (picker) {
                    PickerType.BIG_LOCK -> caps.bigFreqs
                    PickerType.LIT_LOCK -> caps.litFreqs
                    PickerType.GPU_LOCK -> caps.gpuFreqs
                    else -> emptyList()
                }
                val maxGpuKhz = caps.gpuFreqs.getOrNull(1) ?: 598000
                val current = when (picker) {
                    PickerType.BIG_LOCK -> status.bigLockKhz
                    PickerType.LIT_LOCK -> status.litLockKhz
                    PickerType.GPU_LOCK -> status.gpuMaxLockKhz
                    else -> 0
                }
                val title = when (picker) {
                    PickerType.BIG_LOCK -> "Big cluster lock"
                    PickerType.LIT_LOCK -> "Little cluster lock"
                    PickerType.GPU_LOCK -> "GPU max frequency"
                    else -> ""
                }
                OptionPickerDialog(
                    title = title,
                    options = options.map { khz ->
                        when {
                            khz == 0 && picker == PickerType.GPU_LOCK -> "Unlocked (${maxGpuKhz / 1000} MHz)"
                            khz == maxGpuKhz && picker == PickerType.GPU_LOCK -> "${khz / 1000} MHz (max / unlocked)"
                            khz == 0 -> "Unlocked (dynamic)"
                            else -> "${khz / 1000} MHz"
                        }
                    },
                    selectedIndex = options.indexOf(current).coerceAtLeast(0),
                    onDismiss = { activePicker = null },
                    onSelect = { idx ->
                        val khz = options[idx]
                        activePicker = null
                        scope.launch {
                            when (picker) {
                                PickerType.GPU_LOCK -> {
                                    val ok = KernelRepository.applyGpuMaxLock(khz)
                                    if (ok) BootConfig.update(context) { it.copy(gpuMaxKhz = khz) }
                                    val msg = if (khz == 0) "GPU max frequency unlocked" else "GPU capped at ${khz / 1000} MHz"
                                    showFeedback(ok, msg)
                                }
                                else -> {
                                    val isBig = picker == PickerType.BIG_LOCK
                                    val maxBig = caps.bigFreqs.getOrElse(1) { 2860000 }
                                    val ok = KernelRepository.applyFrequencyLock(isBig, khz, maxBig)
                                    val cluster = if (isBig) "Big cluster" else "Little cluster"
                                    val msg = if (khz == 0) "$cluster unlocked" else "$cluster locked at ${khz / 1000} MHz"
                                    showFeedback(ok, msg)
                                }
                            }
                            refreshNow()
                        }
                    },
                )
            }
            PickerType.IO_SCHED -> {
                OptionPickerDialog(
                    title = "I/O scheduler",
                    options = caps.ioSchedulers,
                    selectedIndex = caps.ioSchedulers.indexOf(status.ioScheduler).coerceAtLeast(0),
                    onDismiss = { activePicker = null },
                    onSelect = { idx ->
                        val sched = caps.ioSchedulers[idx]
                        activePicker = null
                        scope.launch {
                            val ok = KernelRepository.applyIoScheduler(sched)
                            if (ok) BootConfig.update(context) { it.copy(ioScheduler = sched) }
                            showFeedback(ok, "I/O scheduler set to $sched")
                            refreshNow()
                        }
                    },
                )
            }
            PickerType.TCP_CONG -> {
                OptionPickerDialog(
                    title = "TCP congestion control",
                    options = caps.tcpAlgorithms,
                    selectedIndex = caps.tcpAlgorithms.indexOf(status.tcpCongestion).coerceAtLeast(0),
                    onDismiss = { activePicker = null },
                    onSelect = { idx ->
                        val algo = caps.tcpAlgorithms[idx]
                        activePicker = null
                        scope.launch {
                            val ok = KernelRepository.applyTcpCongestion(algo)
                            if (ok) BootConfig.update(context) { it.copy(tcpCongestion = algo) }
                            showFeedback(ok, "TCP congestion set to $algo")
                            refreshNow()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun OptionPickerDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
        title = { Text(title) },
        text = {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(options.indices.toList()) { idx ->
                    val selected = idx == selectedIndex
                    Surface(
                        shape = CircleShape,
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .clickable { onSelect(idx) },
                    ) {
                        Text(
                            text = options[idx],
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TelemetryScreen(
    connectionState: ConnectionState,
    status: KernelStatus,
    bigHistory: List<Float>,
    onRetry: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (connectionState != ConnectionState.CONNECTED) {
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "STATUS",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (connectionState == ConnectionState.LOADING) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                LoadingIndicator()
                                Column {
                                    Text(
                                        text = "Checking kernel hooks…",
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Text(
                                        text = "Reading /sys/kernel/arr3sx.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Root access unavailable",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Grant root permission in KernelSU / BakaSU to read live telemetry and apply controls.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            FilledTonalButton(onClick = onRetry, shape = CircleShape) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(22.dp)) {
                    Text(
                        text = "BIG CLUSTER",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = if (connectionState == ConnectionState.CONNECTED) {
                                (status.bigCurKhz / 1000).toString()
                            } else {
                                "—"
                            },
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "MHz",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (status.bigLockKhz > 0) {
                            "Locked at ${status.bigLockKhz / 1000} MHz"
                        } else {
                            "Dynamic, max ${status.bigMaxKhz / 1000} MHz"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (bigHistory.size >= 2) {
                        Spacer(Modifier.height(14.dp))
                        Sparkline(
                            points = bigHistory,
                            maxValue = 2900f,
                            lineColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                        )
                    }
                }
            }
        }

        item {
            val tempContainer by animateColorAsState(
                targetValue = when {
                    status.tempC >= 80f -> MaterialTheme.colorScheme.errorContainer
                    status.tempC >= 65f -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "tempContainer",
            )
            val tempContent by animateColorAsState(
                targetValue = when {
                    status.tempC >= 80f -> MaterialTheme.colorScheme.onErrorContainer
                    status.tempC >= 65f -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "tempContent",
            )
            val tempLevel = when {
                status.tempC >= 80f -> "Hot · "
                status.tempC >= 65f -> "Warm · "
                else -> ""
            }
            val protectionText = when (status.thermalMode) {
                ThermalMode.STOCK -> "Stock protection"
                ThermalMode.CUSTOM -> "Limit ${status.thermalLimitC} °C"
                ThermalMode.FULL_OFF -> "Protection off"
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StatTile(
                    eyebrow = "LITTLE CLUSTER",
                    value = "${status.litCurKhz / 1000} MHz",
                    supporting = if (status.litLockKhz > 0) {
                        "Locked at ${status.litLockKhz / 1000} MHz"
                    } else {
                        "Dynamic"
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    eyebrow = "CPU TEMP",
                    value = String.format(Locale.US, "%.1f °C", status.tempC),
                    supporting = tempLevel + protectionText,
                    containerColor = tempContainer,
                    contentColor = tempContent,
                    supportingColor = tempContent,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StatTile(
                    eyebrow = "MALI GPU",
                    value = if (status.gpuCurKhz > 0) "${status.gpuCurKhz / 1000} MHz" else "—",
                    supporting = "${status.gpuUtilPct}% load" +
                        if (status.gpuMaxLockKhz > 0) " · cap ${status.gpuMaxLockKhz / 1000}" else "",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    eyebrow = "BATTERY",
                    value = "${status.batteryPct}%",
                    supporting = String.format(
                        Locale.US,
                        "%.1f °C · %d mA",
                        status.batteryTempC,
                        status.batteryCurrentMa,
                    ),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                StatTile(
                    eyebrow = "ONLINE CORES",
                    value = status.onlineCpus,
                    supporting = "CPU indices online",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    eyebrow = "OCP GUARD",
                    value = if (status.ocpGuard) "On" else "Off",
                    supporting = "${status.ocpEvents} ${if (status.ocpEvents == 1) "event" else "events"}",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Sparkline(
    points: List<Float>,
    maxValue: Float,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
        val path = Path()
        points.forEachIndexed { idx, value ->
            val x = idx * stepX
            val ratio = (value / maxValue).coerceIn(0f, 1f)
            val y = size.height - (ratio * size.height)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun StatTile(
    eyebrow: String,
    value: String,
    supporting: String,
    containerColor: Color,
    contentColor: Color,
    supportingColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = containerColor,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = supportingColor,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = contentColor,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = supportingColor,
            )
        }
    }
}

@Composable
private fun ControlsScreen(
    connected: Boolean,
    hasHook: Boolean,
    status: KernelStatus,
    caps: SystemCapabilities,
    sliderValue: Float,
    swapSlider: Float,
    onProfileSelect: (PerformanceProfile) -> Unit,
    onOcToggle: (Boolean) -> Unit,
    onOcpToggle: (Boolean) -> Unit,
    onOpenPicker: (PickerType) -> Unit,
    onThermalSelect: (ThermalMode) -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderCommit: (Float) -> Unit,
    onSwapChange: (Float) -> Unit,
    onSwapCommit: (Float) -> Unit,
    onChargeBypassToggle: (Boolean) -> Unit,
    chargeSlider: Float,
    onUsbFastChargeToggle: (Boolean) -> Unit,
    onChargeSliderChange: (Float) -> Unit,
    onChargeSliderCommit: (Float) -> Unit,
    onHbmToggle: (Boolean) -> Unit,
    onMifBoostToggle: (Boolean) -> Unit,
    onCamBoostToggle: (Boolean) -> Unit,
) {
    val hookEnabled = connected && hasHook
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (connected) 1f else 0.38f),
    ) {
        item {
            SectionTitle("Performance profile")
            ExpressiveSegmentedRow(
                labels = PerformanceProfile.entries.map { it.label },
                selectedIndex = status.profile.id,
                dangerIndex = PerformanceProfile.EXTREME.id,
                enabled = hookEnabled,
                onSelect = { onProfileSelect(PerformanceProfile.fromId(it)) },
            )
        }

        item {
            SectionTitle("Overclock")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedSwitchRow(
                    title = "Overclock",
                    supporting = "Allow the big cluster to boost up to 2860 MHz",
                    checked = status.ocEnabled,
                    enabled = hookEnabled,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onCheckedChange = onOcToggle,
                )
                GroupedSwitchRow(
                    title = "Dynamic OCP guard",
                    supporting = "Steps clocks down on BUCK2 overcurrent. Keep this on.",
                    checked = status.ocpGuard,
                    enabled = hookEnabled,
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                    onCheckedChange = onOcpToggle,
                )
            }
        }

        item {
            SectionTitle("Frequency lock")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedValueRow(
                    title = "Big cluster",
                    supporting = "Locking above 2652 MHz keeps one big core online.",
                    value = if (status.bigLockKhz > 0) "${status.bigLockKhz / 1000} MHz" else "Unlocked",
                    enabled = hookEnabled,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onClick = { onOpenPicker(PickerType.BIG_LOCK) },
                )
                GroupedValueRow(
                    title = "Little cluster",
                    supporting = null,
                    value = if (status.litLockKhz > 0) "${status.litLockKhz / 1000} MHz" else "Unlocked",
                    enabled = hookEnabled,
                    shape = RoundedCornerShape(4.dp),
                    onClick = { onOpenPicker(PickerType.LIT_LOCK) },
                )
                GroupedValueRow(
                    title = "Mali GPU max",
                    supporting = "Cap maximum GPU frequency",
                    value = if (status.gpuMaxLockKhz > 0) "${status.gpuMaxLockKhz / 1000} MHz" else "Unlocked (${(caps.gpuFreqs.getOrNull(1) ?: 598000) / 1000} MHz)",
                    enabled = connected,
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                    onClick = { onOpenPicker(PickerType.GPU_LOCK) },
                )
            }
        }

        item {
            SectionTitle("Thermal protection")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(modifier = Modifier.padding(12.dp)) {
                        ExpressiveSegmentedRow(
                            labels = ThermalMode.entries.map { it.label },
                            selectedIndex = status.thermalMode.id,
                            dangerIndex = ThermalMode.FULL_OFF.id,
                            enabled = hookEnabled,
                            onSelect = { onThermalSelect(ThermalMode.fromId(it)) },
                        )
                    }
                }

                val isCustom = status.thermalMode == ThermalMode.CUSTOM
                val descShape = if (isCustom) {
                    RoundedCornerShape(4.dp)
                } else {
                    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp)
                }
                Surface(
                    shape = descShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val desc = when (status.thermalMode) {
                        ThermalMode.STOCK -> "Stock protection: 60 °C switch-on, 83 °C throttle, 115 °C critical."
                        ThermalMode.CUSTOM -> "Switch-on at ${(status.thermalLimitC - 15).coerceAtLeast(45)} °C, throttle target ${status.thermalLimitC} °C."
                        ThermalMode.FULL_OFF -> "Software thermal limits and the software critical reboot are bypassed."
                    }
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (status.thermalMode == ThermalMode.FULL_OFF) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }

                AnimatedVisibility(
                    visible = isCustom,
                    enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                    exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Throttle target",
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "${sliderValue.toInt()} °C",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                FilledTonalButton(
                                    onClick = { onSliderCommit(sliderValue - 5f) },
                                    enabled = hookEnabled,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text("−5")
                                }
                                Slider(
                                    value = sliderValue,
                                    onValueChange = onSliderChange,
                                    onValueChangeFinished = { onSliderCommit(sliderValue) },
                                    valueRange = KernelRepository.THERMAL_MIN_C.toFloat()..KernelRepository.THERMAL_MAX_C.toFloat(),
                                    enabled = hookEnabled,
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = { onSliderCommit(sliderValue + 5f) },
                                    enabled = hookEnabled,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text("+5")
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionTitle("System & I/O")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedValueRow(
                    title = "I/O scheduler",
                    supporting = "Block queue scheduler for internal storage",
                    value = status.ioScheduler,
                    enabled = connected,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onClick = { onOpenPicker(PickerType.IO_SCHED) },
                )
                GroupedValueRow(
                    title = "TCP congestion",
                    supporting = "Network congestion control algorithm",
                    value = status.tcpCongestion,
                    enabled = connected,
                    shape = RoundedCornerShape(4.dp),
                    onClick = { onOpenPicker(PickerType.TCP_CONG) },
                )
                Surface(
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "VM swappiness",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = swapSlider.toInt().toString(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = swapSlider,
                            onValueChange = onSwapChange,
                            onValueChangeFinished = { onSwapCommit(swapSlider) },
                            valueRange = 0f..200f,
                            enabled = connected,
                        )
                    }
                }
            }
        }

        item {
            SectionTitle("Battery & charging")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedSwitchRow(
                    title = "Pause charging (bypass)",
                    supporting = "Stops charging while plugged in to reduce battery heat.",
                    checked = status.chargeBypass,
                    enabled = connected,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onCheckedChange = onChargeBypassToggle,
                )
                GroupedSwitchRow(
                    title = "USB fast charge",
                    supporting = "Allows higher current draw from USB ports.",
                    checked = status.usbFastCharge,
                    enabled = connected,
                    shape = RoundedCornerShape(4.dp),
                    onCheckedChange = onUsbFastChargeToggle,
                )
                Surface(
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Charge current limit",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${chargeSlider.toInt()}%",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = chargeSlider,
                            onValueChange = onChargeSliderChange,
                            onValueChangeFinished = { onChargeSliderCommit(chargeSlider) },
                            valueRange = 10f..100f,
                            enabled = connected,
                        )
                    }
                }
            }
        }

        item {
            SectionTitle("Display & bus boost")
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                GroupedSwitchRow(
                    title = "High brightness mode (HBM)",
                    supporting = "Forces outdoor peak OLED brightness.",
                    checked = status.hbmEnabled,
                    enabled = connected,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onCheckedChange = onHbmToggle,
                )
                GroupedSwitchRow(
                    title = "MIF memory bus boost",
                    supporting = "Raises minimum memory bus clock to 1352 MHz for smoother UI.",
                    checked = status.mifBoost,
                    enabled = connected,
                    shape = RoundedCornerShape(4.dp),
                    onCheckedChange = onMifBoostToggle,
                )
                GroupedSwitchRow(
                    title = "Camera ISP boost",
                    supporting = "Raises minimum CAM devfreq clock to 690 MHz to reduce shutter lag.",
                    checked = status.camBoost,
                    enabled = connected,
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                    onCheckedChange = onCamBoostToggle,
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    applyOnBoot: Boolean,
    onApplyOnBootChange: (Boolean) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            SectionTitle("Startup")
            GroupedSwitchRow(
                title = "Apply on boot",
                supporting = "Restore your saved profile, overclock, thermal, GPU, and I/O settings after reboot.",
                checked = applyOnBoot,
                enabled = true,
                shape = RoundedCornerShape(28.dp),
                onCheckedChange = onApplyOnBootChange,
            )
        }
        item {
            SectionTitle("Theme")
            ExpressiveSegmentedRow(
                labels = ThemeMode.entries.map { it.label },
                selectedIndex = themeMode.id,
                dangerIndex = -1,
                enabled = true,
                onSelect = { onThemeModeChange(ThemeMode.fromId(it)) },
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "On Android 12 and newer, colors automatically adapt to your wallpaper using Material You dynamic color.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 8.dp),
    )
}

@Composable
private fun ExpressiveSegmentedRow(
    labels: List<String>,
    selectedIndex: Int,
    dangerIndex: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val isDanger = index == dangerIndex
            val startCorner by animateDpAsState(
                targetValue = if (selected || index == 0) 24.dp else 8.dp,
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
                label = "segStart$index",
            )
            val endCorner by animateDpAsState(
                targetValue = if (selected || index == labels.lastIndex) 24.dp else 8.dp,
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
                label = "segEnd$index",
            )
            val bg by animateColorAsState(
                targetValue = when {
                    selected && isDanger -> MaterialTheme.colorScheme.errorContainer
                    selected -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "segBg$index",
            )
            val fg by animateColorAsState(
                targetValue = when {
                    selected && isDanger -> MaterialTheme.colorScheme.onErrorContainer
                    selected -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                label = "segFg$index",
            )
            val shape = RoundedCornerShape(
                topStart = startCorner,
                bottomStart = startCorner,
                topEnd = endCorner,
                bottomEnd = endCorner,
            )
            Surface(
                shape = shape,
                color = bg,
                modifier = Modifier
                    .weight(1f)
                    .clip(shape)
                    .clickable(enabled = enabled) { onSelect(index) },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupedSwitchRow(
    title: String,
    supporting: String,
    checked: Boolean,
    enabled: Boolean,
    shape: RoundedCornerShape,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(16.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
private fun GroupedValueRow(
    title: String,
    supporting: String?,
    value: String,
    enabled: Boolean,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (supporting != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
