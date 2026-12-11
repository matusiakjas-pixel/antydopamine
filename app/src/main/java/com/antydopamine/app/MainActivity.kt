package com.antydopamine.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class BottomTab(val label: String) {
    TODAY("Today"),
    LIMITS("Limits"),
    MODES("Modes"),
}

private data class GreyPalette(
    val canvas: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val border: Color,
    val ink: Color,
    val inkMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
)

private val LightGrey = GreyPalette(
    canvas = Color(0xFFEFEFEF),
    surface = Color(0xFFF8F8F9),
    surfaceMuted = Color(0xFFE4E4E7),
    border = Color(0xFFDCDCE0),
    ink = Color(0xFF18181B),
    inkMuted = Color(0xFF71717A),
    accent = Color(0xFF18181B),
    onAccent = Color(0xFFF4F4F5),
    danger = Color(0xFF94443F),
)

private val DarkGrey = GreyPalette(
    canvas = Color(0xFF111113),
    surface = Color(0xFF1A1A1D),
    surfaceMuted = Color(0xFF27272A),
    border = Color(0xFF2C2C30),
    ink = Color(0xFFF4F4F5),
    inkMuted = Color(0xFFA1A1AA),
    accent = Color(0xFFF4F4F5),
    onAccent = Color(0xFF18181B),
    danger = Color(0xFFD97770),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AntyDopamineRoot()
        }
    }
}

@Composable
private fun AntyDopamineRoot() {
    val context = LocalContext.current
    val store = remember { RuleStore(context) }
    val usageRepo = remember { UsageStatsRepository(context) }

    var config by remember { mutableStateOf(store.load()) }
    var activeTab by remember { mutableStateOf(BottomTab.TODAY) }
    var editingApps by remember { mutableStateOf(false) }
    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var usageEnabled by remember { mutableStateOf(usageRepo.hasUsagePermission()) }
    var usageList by remember { mutableStateOf(usageRepo.getTodayUsage(config.selectedApps)) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var showNewModeDialog by remember { mutableStateOf(false) }
    var pendingStrictUnlock by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val palette = if (config.darkTheme) DarkGrey else LightGrey

    fun saveConfig(updated: ShieldConfig) {
        config = updated
        store.save(updated)
        usageList = usageRepo.getTodayUsage(updated.selectedApps)
    }

    fun refreshAll() {
        val fresh = store.load()
        accessibilityEnabled = isAccessibilityEnabled(context)
        usageEnabled = usageRepo.hasUsagePermission()
        usageList = usageRepo.getTodayUsage(fresh.selectedApps)
        config = fresh
        nowMs = System.currentTimeMillis()
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
            val fresh = store.load()
            if (fresh.blockedTodayCount != config.blockedTodayCount ||
                fresh.feedRules != config.feedRules
            ) {
                config = fresh
            }
        }
    }

    val scheme = if (config.darkTheme) {
        darkColorScheme(
            background = palette.canvas,
            surface = palette.surface,
            primary = palette.accent,
            onPrimary = palette.onAccent,
            onBackground = palette.ink,
            onSurface = palette.ink,
        )
    } else {
        lightColorScheme(
            background = palette.canvas,
            surface = palette.surface,
            primary = palette.accent,
            onPrimary = palette.onAccent,
            onBackground = palette.ink,
            onSurface = palette.ink,
        )
    }

    MaterialTheme(colorScheme = scheme) {
        if (!config.onboardingDone || editingApps) {
            AppSelectionScreen(
                initialSelected = config.selectedApps,
                isFirstLaunch = !config.onboardingDone,
                palette = palette,
                onConfirm = { chosen ->
                    saveConfig(
                        config.copy(
                            onboardingDone = true,
                            selectedApps = chosen,
                        )
                    )
                    editingApps = false
                },
                onCancel = if (config.onboardingDone) ({ editingApps = false }) else null
            )
            return@MaterialTheme
        }

        Scaffold(
            containerColor = palette.canvas,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.canvas)
                        .statusBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "antydopamine",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { refreshAll() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = palette.inkMuted)
                        }
                        IconButton(onClick = { saveConfig(config.copy(darkTheme = !config.darkTheme)) }) {
                            Icon(
                                imageVector = if (config.darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = "Theme",
                                tint = palette.inkMuted
                            )
                        }
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = palette.surface,
                    tonalElevation = 0.dp
                ) {
                    BottomTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val icon = when (tab) {
                            BottomTab.TODAY -> Icons.Rounded.Home
                            BottomTab.LIMITS -> Icons.Rounded.Tune
                            BottomTab.MODES -> Icons.Rounded.Timer
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = palette.ink,
                                selectedTextColor = palette.ink,
                                unselectedIconColor = palette.inkMuted,
                                unselectedTextColor = palette.inkMuted,
                                indicatorColor = palette.surfaceMuted,
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (activeTab) {
                    BottomTab.TODAY -> TodayTab(
                        config = config,
                        palette = palette,
                        nowMs = nowMs,
                        accessibilityEnabled = accessibilityEnabled,
                        usageEnabled = usageEnabled,
                        usageList = usageList,
                        onOpenAccessibility = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onOpenUsage = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        },
                        onStartMode = { mode ->
                            saveConfig(
                                config.copy(
                                    activeModeId = mode.id,
                                    activeFocusEndsAtMs = System.currentTimeMillis() + mode.durationMinutes * 60_000L,
                                    activeFocusStrict = mode.strictLock,
                                )
                            )
                        },
                        onStopMode = {
                            val stopAction = {
                                val elapsedMin = ((config.activeFocusEndsAtMs - nowMs) / 60_000L).toInt()
                                val modeDur = config.focusModes.firstOrNull { it.id == config.activeModeId }?.durationMinutes ?: 0
                                val done = (modeDur - elapsedMin).coerceAtLeast(0)
                                saveConfig(
                                    config.copy(
                                        activeModeId = null,
                                        activeFocusEndsAtMs = 0L,
                                        activeFocusStrict = false,
                                        focusedMinutesToday = config.focusedMinutesToday + done,
                                    )
                                )
                            }
                            if (config.activeFocusStrict || config.strictLockEnabled) {
                                pendingStrictUnlock = "End Focus Session" to stopAction
                            } else {
                                stopAction()
                            }
                        }
                    )

                    BottomTab.LIMITS -> LimitsTab(
                        config = config,
                        palette = palette,
                        onEditApps = { editingApps = true },
                        onChangeFeedLimit = { key, newMinutes ->
                            val current = config.feedRules[key]?.limitMinutes ?: 0
                            val applyChange = {
                                val updatedMap = config.feedRules.toMutableMap()
                                val existing = updatedMap[key] ?: FeedLimitRule()
                                updatedMap[key] = existing.copy(limitMinutes = newMinutes)
                                saveConfig(config.copy(feedRules = updatedMap))
                            }
                            if (config.strictLockEnabled && newMinutes > current) {
                                pendingStrictUnlock = "Increase ${key.label} limit" to applyChange
                            } else {
                                applyChange()
                            }
                        },
                        onChangeDailyBudget = { newBudget ->
                            saveConfig(config.copy(dailyBudgetMinutes = newBudget))
                        },
                        onToggleStrictLock = { enable ->
                            if (!enable && config.strictLockEnabled) {
                                pendingStrictUnlock = "Disable Strict Lock" to {
                                    saveConfig(config.copy(strictLockEnabled = false))
                                }
                            } else {
                                saveConfig(config.copy(strictLockEnabled = enable))
                            }
                        }
                    )

                    BottomTab.MODES -> ModesTab(
                        config = config,
                        palette = palette,
                        nowMs = nowMs,
                        onStartMode = { mode ->
                            saveConfig(
                                config.copy(
                                    activeModeId = mode.id,
                                    activeFocusEndsAtMs = System.currentTimeMillis() + mode.durationMinutes * 60_000L,
                                    activeFocusStrict = mode.strictLock,
                                )
                            )
                        },
                        onStopMode = {
                            val stopAction = {
                                saveConfig(
                                    config.copy(
                                        activeModeId = null,
                                        activeFocusEndsAtMs = 0L,
                                        activeFocusStrict = false,
                                    )
                                )
                            }
                            if (config.activeFocusStrict || config.strictLockEnabled) {
                                pendingStrictUnlock = "End Focus Session" to stopAction
                            } else {
                                stopAction()
                            }
                        },
                        onToggleSchedule = { modeId ->
                            val updated = config.focusModes.map {
                                if (it.id == modeId) it.copy(scheduleEnabled = !it.scheduleEnabled) else it
                            }
                            saveConfig(config.copy(focusModes = updated))
                        },
                        onDeleteMode = { modeId ->
                            saveConfig(config.copy(focusModes = config.focusModes.filterNot { it.id == modeId }))
                        },
                        onNewModeClick = { showNewModeDialog = true }
                    )
                }
            }
        }

        if (showNewModeDialog) {
            NewFocusModeDialog(
                availableFeeds = config.activeFeeds,
                palette = palette,
                onDismiss = { showNewModeDialog = false },
                onCreate = { created ->
                    saveConfig(config.copy(focusModes = config.focusModes + created))
                    showNewModeDialog = false
                }
            )
        }

        pendingStrictUnlock?.let { (title, action) ->
            StrictCooldownDialog(
                title = title,
                palette = palette,
                onDismiss = { pendingStrictUnlock = null },
                onConfirm = {
                    action()
                    pendingStrictUnlock = null
                }
            )
        }
    }
}

@Composable
private fun AppSelectionScreen(
    initialSelected: Set<TrackedApp>,
    isFirstLaunch: Boolean,
    palette: GreyPalette,
    onConfirm: (Set<TrackedApp>) -> Unit,
    onCancel: (() -> Unit)?,
) {
    var chosen by remember { mutableStateOf(initialSelected) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "antydopamine",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.inkMuted
                )
                if (onCancel != null) {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = palette.inkMuted)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = if (isFirstLaunch) "Which apps do you use?" else "Your apps",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = palette.ink
            )

            Spacer(Modifier.height(20.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(TrackedApp.entries) { app ->
                    val selected = app in chosen
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) palette.accent else palette.surface)
                            .border(
                                width = 1.dp,
                                color = if (selected) palette.accent else palette.border,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable {
                                chosen = if (selected) chosen - app else chosen + app
                            }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = app.label,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) palette.onAccent else palette.ink
                        )
                        if (selected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = palette.onAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Button(
            enabled = chosen.isNotEmpty(),
            onClick = { onConfirm(chosen) },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                text = if (chosen.isEmpty()) "Select at least 1 app"
                else if (isFirstLaunch) "Continue (${chosen.size})"
                else "Save (${chosen.size})",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TodayTab(
    config: ShieldConfig,
    palette: GreyPalette,
    nowMs: Long,
    accessibilityEnabled: Boolean,
    usageEnabled: Boolean,
    usageList: List<AppUsageEntry>,
    onOpenAccessibility: () -> Unit,
    onOpenUsage: () -> Unit,
    onStartMode: (FocusModeConfig) -> Unit,
    onStopMode: () -> Unit,
) {
    val totalMinutesToday = usageList.sumOf { it.minutesToday }
    val budgetRatio = (totalMinutesToday.toFloat() / config.dailyBudgetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f)
    val overBudget = totalMinutesToday > config.dailyBudgetMinutes
    val focusRemMs = (config.activeFocusEndsAtMs - nowMs).coerceAtLeast(0L)
    val activeMode = config.focusModes.firstOrNull { it.id == config.activeModeId }
    val activeFeeds = config.activeFeeds

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!accessibilityEnabled || !usageEnabled) {
            item {
                CardBox(palette) {
                    Text("Permissions", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                    Spacer(Modifier.height(10.dp))
                    if (!accessibilityEnabled) {
                        Button(
                            onClick = onOpenAccessibility,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Enable Feed Shield")
                        }
                    }
                    if (!usageEnabled) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onOpenUsage,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Enable Screen Time")
                        }
                    }
                }
            }
        }

        // Focal Daily Budget Ring Card
        item {
            CardBox(palette) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(104.dp)) {
                        CircularProgressIndicator(
                            progress = { budgetRatio },
                            modifier = Modifier.fillMaxSize(),
                            strokeWidth = 8.dp,
                            strokeCap = StrokeCap.Round,
                            color = if (overBudget) palette.danger else palette.ink,
                            trackColor = palette.surfaceMuted,
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = formatMin(totalMinutesToday),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = palette.ink
                            )
                            Text(
                                text = "/ ${formatMin(config.dailyBudgetMinutes)}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = palette.inkMuted
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatLine("Blocked", "${config.blockedTodayCount}", palette)
                        HorizontalDivider(color = palette.border)
                        StatLine("Focus", formatMin(config.focusedMinutesToday), palette)
                        HorizontalDivider(color = palette.border)
                        StatLine(
                            "Strict",
                            if (config.strictLockEnabled) "On" else "Off",
                            palette
                        )
                    }
                }
            }
        }

        // Active Focus Timer or Quick Start Row
        item {
            CardBox(palette) {
                if (focusRemMs > 0L && activeMode != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(activeMode.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                            Text(
                                text = formatClock(focusRemMs),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.ink
                            )
                        }
                        Button(
                            onClick = onStopMode,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop")
                        }
                    }
                } else {
                    Text("Focus", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.inkMuted)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        config.focusModes.take(3).forEach { mode ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.surfaceMuted)
                                    .clickable { onStartMode(mode) }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        mode.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.ink,
                                        maxLines = 1
                                    )
                                    Text(
                                        "${mode.durationMinutes}m",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = palette.inkMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Short-Form Feed Allowances Today (ONLY selected apps)
        item {
            CardBox(palette) {
                Text("Limits", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.inkMuted)
                Spacer(Modifier.height(10.dp))
                activeFeeds.forEachIndexed { idx, key ->
                    val rule = config.feedRules[key] ?: FeedLimitRule()
                    val ratio = if (rule.limitMinutes <= 0) 1f
                    else (rule.usedSecondsToday.toFloat() / (rule.limitMinutes * 60f)).coerceIn(0f, 1f)

                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(key.label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                            Text(
                                text = if (rule.limitMinutes == 0) "Blocked"
                                else "${rule.usedMinutes}m / ${rule.limitMinutes}m",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = if (rule.isExhausted && rule.limitMinutes > 0) palette.danger else palette.inkMuted
                            )
                        }
                        if (rule.limitMinutes > 0) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = if (rule.isExhausted) palette.danger else palette.ink,
                                trackColor = palette.surfaceMuted,
                            )
                        }
                    }
                    if (idx < activeFeeds.lastIndex) {
                        HorizontalDivider(color = palette.border)
                    }
                }
            }
        }

        if (usageList.isNotEmpty()) {
            item {
                CardBox(palette) {
                    Text("Apps today", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = palette.inkMuted)
                    Spacer(Modifier.height(8.dp))
                    usageList.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(entry.label, fontSize = 14.sp, color = palette.ink)
                            Text(
                                formatMin(entry.minutesToday),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                color = palette.inkMuted
                            )
                        }
                        if (idx < usageList.lastIndex) HorizontalDivider(color = palette.border)
                    }
                }
            }
        }
    }
}

@Composable
private fun LimitsTab(
    config: ShieldConfig,
    palette: GreyPalette,
    onEditApps: () -> Unit,
    onChangeFeedLimit: (FeedKey, Int) -> Unit,
    onChangeDailyBudget: (Int) -> Unit,
    onToggleStrictLock: (Boolean) -> Unit,
) {
    val activeFeeds = config.activeFeeds

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daily limits", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                OutlinedButton(
                    onClick = onEditApps,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("Apps (${config.selectedApps.size})", fontSize = 12.sp)
                }
            }
        }

        items(activeFeeds) { key ->
            val rule = config.feedRules[key] ?: FeedLimitRule()
            CardBox(palette) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(key.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        Text(
                            text = "${key.keepsOpen} open · ${rule.usedMinutes}m used",
                            fontSize = 12.sp,
                            color = palette.inkMuted
                        )
                    }
                    Text(
                        text = if (rule.limitMinutes == 0) "0m" else "${rule.limitMinutes}m",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                }

                Spacer(Modifier.height(8.dp))

                Slider(
                    value = rule.limitMinutes.toFloat(),
                    onValueChange = { v ->
                        val snapped = (v / 5f).roundToInt() * 5
                        if (snapped != rule.limitMinutes) {
                            onChangeFeedLimit(key, snapped)
                        }
                    },
                    valueRange = 0f..60f,
                    steps = 11,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0, 10, 20, 30, 60).forEach { preset ->
                        val active = rule.limitMinutes == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accent else palette.surfaceMuted)
                                .clickable { onChangeFeedLimit(key, preset) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (preset == 0) "Off" else "${preset}m",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (active) palette.onAccent else palette.ink
                            )
                        }
                    }
                }
            }
        }

        // Daily Screen Budget & Strict Lock
        item {
            CardBox(palette) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Daily budget", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                    Text(
                        formatMin(config.dailyBudgetMinutes),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                }
                Slider(
                    value = config.dailyBudgetMinutes.toFloat(),
                    onValueChange = { v ->
                        onChangeDailyBudget(((v / 15f).roundToInt() * 15).coerceIn(30, 240))
                    },
                    valueRange = 30f..240f,
                    steps = 13,
                )
                HorizontalDivider(color = palette.border, modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (config.strictLockEnabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            tint = palette.ink,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Strict Lock", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = palette.ink)
                    }
                    Switch(
                        checked = config.strictLockEnabled,
                        onCheckedChange = onToggleStrictLock
                    )
                }
            }
        }
    }
}

@Composable
private fun ModesTab(
    config: ShieldConfig,
    palette: GreyPalette,
    nowMs: Long,
    onStartMode: (FocusModeConfig) -> Unit,
    onStopMode: () -> Unit,
    onToggleSchedule: (String) -> Unit,
    onDeleteMode: (String) -> Unit,
    onNewModeClick: () -> Unit,
) {
    val activeFeedSet = config.activeFeeds.toSet()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Focus modes", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                Button(
                    onClick = onNewModeClick,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New", fontSize = 13.sp)
                }
            }
        }

        items(config.focusModes, key = { it.id }) { mode ->
            val isRunning = config.activeModeId == mode.id && config.activeFocusEndsAtMs > nowMs
            val relevantFeedCount = mode.blockedFeeds.count { it in activeFeedSet }
            CardBox(palette) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(mode.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        Text(
                            text = "${mode.durationMinutes}m · $relevantFeedCount feeds" +
                                if (mode.strictLock) " · Strict" else "",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = palette.inkMuted
                        )
                    }
                    if (mode.isCustom) {
                        IconButton(onClick = { onDeleteMode(mode.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = palette.inkMuted)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = palette.border)
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${pad2(mode.startHour)}:00–${pad2(mode.endHour)}:00",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = palette.inkMuted
                    )
                    Switch(
                        checked = mode.scheduleEnabled,
                        onCheckedChange = { onToggleSchedule(mode.id) }
                    )
                }

                Spacer(Modifier.height(8.dp))

                Button(
                    onClick = { if (isRunning) onStopMode() else onStartMode(mode) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRunning) "Stop" else "Start ${mode.durationMinutes}m")
                }
            }
        }
    }
}

@Composable
private fun NewFocusModeDialog(
    availableFeeds: List<FeedKey>,
    palette: GreyPalette,
    onDismiss: () -> Unit,
    onCreate: (FocusModeConfig) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var duration by remember { mutableIntStateOf(45) }
    var strict by remember { mutableStateOf(true) }
    var selectedFeeds by remember { mutableStateOf(availableFeeds.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("New mode", fontWeight = FontWeight.SemiBold, color = palette.ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Mode name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(25, 45, 60, 90).forEach { m ->
                        val active = duration == m
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.accent else palette.surfaceMuted)
                                .clickable { duration = m }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${m}m",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = if (active) palette.onAccent else palette.ink
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableFeeds.forEach { key ->
                        val checked = key in selectedFeeds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (checked) palette.surfaceMuted else Color.Transparent)
                                .clickable {
                                    selectedFeeds = if (checked) selectedFeeds - key else selectedFeeds + key
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(key.label, fontSize = 13.sp, color = palette.ink)
                            Text(if (checked) "On" else "Off", fontSize = 12.sp, color = palette.inkMuted)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Strict Lock", fontSize = 14.sp, color = palette.ink)
                    Switch(checked = strict, onCheckedChange = { strict = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selectedFeeds.isNotEmpty(),
                onClick = {
                    onCreate(
                        FocusModeConfig(
                            id = "custom_${System.currentTimeMillis()}",
                            name = name.trim(),
                            durationMinutes = duration,
                            strictLock = strict,
                            scheduleEnabled = false,
                            startHour = 9,
                            endHour = 12,
                            blockedFeeds = selectedFeeds,
                            isCustom = true,
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StrictCooldownDialog(
    title: String,
    palette: GreyPalette,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    var secondsLeft by remember { mutableIntStateOf(6) }

    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text(title, fontWeight = FontWeight.SemiBold, color = palette.ink) },
        text = {
            Text(
                text = if (secondsLeft > 0) "Wait ${secondsLeft}s" else "Confirm unlock",
                fontFamily = FontFamily.Monospace,
                fontSize = 16.sp,
                color = palette.inkMuted
            )
        },
        confirmButton = {
            Button(enabled = secondsLeft == 0, onClick = onConfirm) {
                Text(if (secondsLeft > 0) "${secondsLeft}s" else "Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Keep locked") }
        }
    )
}

@Composable
private fun CardBox(
    palette: GreyPalette,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface, RoundedCornerShape(18.dp))
            .border(1.dp, palette.border, RoundedCornerShape(18.dp))
            .padding(16.dp),
        content = content
    )
}

@Composable
private fun StatLine(label: String, value: String, palette: GreyPalette) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = palette.inkMuted)
        Text(value, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.ink)
    }
}

private fun formatMin(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return if (h == 0) "${m}m" else if (m == 0) "${h}h" else "${h}h ${m}m"
}

private fun formatClock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val m = total / 60
    val s = total % 60
    return "${pad2(m.toInt())}:${pad2(s.toInt())}"
}

private fun pad2(v: Int): String = v.toString().padStart(2, '0')

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = "${context.packageName}/${AntyDopamineAccessibilityService::class.java.canonicalName}"
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) {
        if (splitter.next().equals(expected, ignoreCase = true)) return true
    }
    return false
}
