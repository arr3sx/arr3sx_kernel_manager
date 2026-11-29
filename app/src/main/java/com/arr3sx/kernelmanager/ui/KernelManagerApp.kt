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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arr3sx.kernelmanager.data.KernelRepository
import com.arr3sx.kernelmanager.data.KernelStatus
import com.arr3sx.kernelmanager.data.PerformanceProfile
import com.arr3sx.kernelmanager.data.ThemeMode
import com.arr3sx.kernelmanager.data.ThermalMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class Destination(val label: String, val icon: ImageVector) {
    TELEMETRY("Telemetry", Icons.Rounded.Speed),
    CONTROLS("Controls", Icons.Rounded.Tune),
    APPEARANCE("Appearance", Icons.Rounded.Palette),
}

private enum class ConnectionState { LOADING, CONNECTED, ERROR }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun KernelManagerApp(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    var currentTab by remember { mutableStateOf(Destination.TELEMETRY) }
    var connectionState by remember { mutableStateOf(ConnectionState.LOADING) }
    var status by remember { mutableStateOf(KernelStatus()) }
    var bigFreqs by remember { mutableStateOf(KernelRepository.defaultBigFreqs) }
    var litFreqs by remember { mutableStateOf(KernelRepository.defaultLitFreqs) }

    var showFullOffDialog by remember { mutableStateOf(false) }
    var freqPickerIsBig by remember { mutableStateOf<Boolean?>(null) }
    var sliderValue by remember { mutableFloatStateOf(85f) }
    var sliderDragging by remember { mutableStateOf(false) }
    var retryNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val (big, lit) = KernelRepository.loadFrequencies()
        bigFreqs = big
        litFreqs = lit
    }

    LaunchedEffect(retryNonce) {
        while (true) {
            val latest = KernelRepository.readStatus()
            if (latest != null) {
                status = latest
                connectionState = ConnectionState.CONNECTED
                if (!sliderDragging) {
                    sliderValue = latest.thermalLimitC.toFloat()
                }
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
                if (ok) successMessage else "Couldn't apply the change. Check root access and the kernel hook."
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
                            ConnectionState.ERROR -> "No kernel hook"
                            ConnectionState.CONNECTED -> "${status.kernelName} ${status.version} · ${status.profile.label}"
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
                colors = TopAppBarDefaults.largeTopAppBarColors(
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
                    onRetry = {
                        connectionState = ConnectionState.LOADING
                        retryNonce++
                    },
                )
                Destination.CONTROLS -> ControlsScreen(
                    enabled = connectionState == ConnectionState.CONNECTED,
                    status = status,
                    sliderValue = sliderValue,
                    onProfileSelect = { profile ->
                        scope.launch {
                            val ok = KernelRepository.applyNode("profile", profile.id.toString())
                            showFeedback(ok, "${profile.label} profile applied")
                            refreshNow()
                        }
                    },
                    onOcToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyNode("oc_enable", if (on) "1" else "0")
                            showFeedback(ok, if (on) "Overclock enabled" else "Overclock disabled")
                            refreshNow()
                        }
                    },
                    onOcpToggle = { on ->
                        scope.launch {
                            val ok = KernelRepository.applyNode("ocp_guard", if (on) "1" else "0")
                            showFeedback(ok, if (on) "OCP guard enabled" else "OCP guard disabled")
                            refreshNow()
                        }
                    },
                    onPickBigLock = { freqPickerIsBig = true },
                    onPickLitLock = { freqPickerIsBig = false },
                    onThermalSelect = { mode ->
                        if (mode == ThermalMode.FULL_OFF) {
                            showFullOffDialog = true
                        } else {
                            scope.launch {
                                val target = sliderValue.toInt()
                                val ok = KernelRepository.applyThermalMode(mode, target)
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
                            showFeedback(ok, "Throttle target set to $target °C")
                            refreshNow()
                        }
                    },
                )
                Destination.APPEARANCE -> AppearanceScreen(
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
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

    freqPickerIsBig?.let { isBig ->
        val options = if (isBig) bigFreqs else litFreqs
        val current = if (isBig) status.bigLockKhz else status.litLockKhz
        AlertDialog(
            onDismissRequest = { freqPickerIsBig = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
            title = { Text(if (isBig) "Big cluster lock" else "Little cluster lock") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(options) { khz ->
                        val selected = khz == current
                        val label = if (khz == 0) "Unlocked (dynamic)" else "${khz / 1000} MHz"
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
                                .clickable {
                                    freqPickerIsBig = null
                                    scope.launch {
                                        val maxBig = bigFreqs.getOrElse(1) { 2860000 }
                                        val ok = KernelRepository.applyFrequencyLock(isBig, khz, maxBig)
                                        val cluster = if (isBig) "Big cluster" else "Little cluster"
                                        val msg = if (khz == 0) {
                                            "$cluster unlocked"
                                        } else {
                                            "$cluster locked at ${khz / 1000} MHz"
                                        }
                                        showFeedback(ok, msg)
                                        refreshNow()
                                    }
                                },
                        ) {
                            Text(
                                text = label,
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
                TextButton(onClick = { freqPickerIsBig = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TelemetryScreen(
    connectionState: ConnectionState,
    status: KernelStatus,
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
                                text = "Kernel hook not found",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Make sure root access is granted and the arr3sx kernel is running. " +
                                    "This app reads and writes /sys/kernel/arr3sx.",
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
                    eyebrow = "TEMPERATURE",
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
private fun StatTile(
    eyebrow: String,
    value: String,
    supporting: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    supportingColor: androidx.compose.ui.graphics.Color,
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
    enabled: Boolean,
    status: KernelStatus,
    sliderValue: Float,
    onProfileSelect: (PerformanceProfile) -> Unit,
    onOcToggle: (Boolean) -> Unit,
    onOcpToggle: (Boolean) -> Unit,
    onPickBigLock: () -> Unit,
    onPickLitLock: () -> Unit,
    onThermalSelect: (ThermalMode) -> Unit,
    onSliderChange: (Float) -> Unit,
    onSliderCommit: (Float) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxSize()
            .alpha(if (enabled) 1f else 0.38f),
    ) {
        item {
            SectionTitle("Performance profile")
            ExpressiveSegmentedRow(
                labels = PerformanceProfile.entries.map { it.label },
                selectedIndex = status.profile.id,
                dangerIndex = PerformanceProfile.EXTREME.id,
                enabled = enabled,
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
                    enabled = enabled,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onCheckedChange = onOcToggle,
                )
                GroupedSwitchRow(
                    title = "Dynamic OCP guard",
                    supporting = "Steps clocks down on BUCK2 overcurrent. Keep this on.",
                    checked = status.ocpGuard,
                    enabled = enabled,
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
                    enabled = enabled,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                    onClick = onPickBigLock,
                )
                GroupedValueRow(
                    title = "Little cluster",
                    supporting = null,
                    value = if (status.litLockKhz > 0) "${status.litLockKhz / 1000} MHz" else "Unlocked",
                    enabled = enabled,
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                    onClick = onPickLitLock,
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
                            enabled = enabled,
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
                                    enabled = enabled,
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
                                    enabled = enabled,
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = { onSliderCommit(sliderValue + 5f) },
                                    enabled = enabled,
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
    }
}

@Composable
private fun AppearanceScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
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
