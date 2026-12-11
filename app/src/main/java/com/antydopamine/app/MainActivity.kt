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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CanvasGrey = Color(0xFFEFEFEF)
private val CardGrey = Color(0xFFF8F8F9)
private val BorderGrey = Color(0xFFDCDCE0)
private val InkDark = Color(0xFF18181B)
private val InkMuted = Color(0xFF71717A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    background = CanvasGrey,
                    surface = CardGrey,
                    primary = InkDark,
                    onPrimary = Color.White,
                    onBackground = InkDark,
                    onSurface = InkDark,
                )
            ) {
                AntyDopamineNativeScreen()
            }
        }
    }
}

@Composable
fun AntyDopamineNativeScreen() {
    val context = LocalContext.current
    val store = remember { RuleStore(context) }
    val usageRepo = remember { UsageStatsRepository(context) }

    var config by remember { mutableStateOf(store.load()) }
    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var usageEnabled by remember { mutableStateOf(usageRepo.hasUsagePermission()) }
    var usageList by remember { mutableStateOf(usageRepo.getTodayUsage()) }

    fun updateConfig(updated: ShieldConfig) {
        config = updated
        store.save(updated)
    }

    val totalMinutesToday = usageList.sumOf { it.minutesToday }
    val focusRemainingMin = ((config.activeFocusEndsAtMs - System.currentTimeMillis()) / 60_000L)
        .coerceAtLeast(0L)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasGrey)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 48.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("antydopamine", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = InkDark)
                    Text("Native offline feed blocker", fontSize = 13.sp, color = InkMuted)
                }
                OutlinedButton(
                    onClick = {
                        accessibilityEnabled = isAccessibilityEnabled(context)
                        usageEnabled = usageRepo.hasUsagePermission()
                        usageList = usageRepo.getTodayUsage()
                        config = store.load()
                    }
                ) {
                    Text("Refresh")
                }
            }
        }

        // System Permissions Card
        if (!accessibilityEnabled || !usageEnabled) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardGrey, RoundedCornerShape(16.dp))
                        .border(1.dp, BorderGrey, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Required Android Permissions", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    if (!accessibilityEnabled) {
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("1. Enable Accessibility Feed Shield")
                        }
                    }
                    if (!usageEnabled) {
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("2. Grant Screen Time Usage Access")
                        }
                    }
                }
            }
        }

        // Real Screen Time & Focus Summary
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardGrey, RoundedCornerShape(16.dp))
                    .border(1.dp, BorderGrey, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Today's Real Screen Time", fontSize = 13.sp, color = InkMuted)
                Text(
                    "${totalMinutesToday}m / ${config.dailyBudgetMinutes}m",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = InkDark
                )
                Text(
                    "Short-form feeds blocked today: ${config.blockedTodayCount}",
                    fontSize = 13.sp,
                    color = InkMuted
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            updateConfig(
                                config.copy(
                                    activeFocusEndsAtMs = System.currentTimeMillis() + 60 * 60_000L
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (focusRemainingMin > 0) "Focus (${focusRemainingMin}m)" else "Start 60m Focus")
                    }
                    if (focusRemainingMin > 0 && !config.strictLockEnabled) {
                        OutlinedButton(
                            onClick = { updateConfig(config.copy(activeFocusEndsAtMs = 0L)) }
                        ) {
                            Text("Stop")
                        }
                    }
                }
            }
        }

        // Surgical Feed Toggles
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CardGrey, RoundedCornerShape(16.dp))
                    .border(1.dp, BorderGrey, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Surgical Feed Shields", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                ShieldSwitchRow(
                    title = "YouTube Shorts",
                    subtitle = "Keeps long-form videos & search open",
                    checked = config.blockYoutubeShorts,
                    onCheckedChange = { updateConfig(config.copy(blockYoutubeShorts = it)) }
                )
                HorizontalDivider(color = BorderGrey)
                ShieldSwitchRow(
                    title = "Instagram Reels",
                    subtitle = "Keeps Direct Messages open",
                    checked = config.blockInstagramReels,
                    onCheckedChange = { updateConfig(config.copy(blockInstagramReels = it)) }
                )
                HorizontalDivider(color = BorderGrey)
                ShieldSwitchRow(
                    title = "Instagram Explore",
                    subtitle = "Blocks algorithmic discovery grid",
                    checked = config.blockInstagramExplore,
                    onCheckedChange = { updateConfig(config.copy(blockInstagramExplore = it)) }
                )
                HorizontalDivider(color = BorderGrey)
                ShieldSwitchRow(
                    title = "Facebook Reels",
                    subtitle = "Keeps Messenger & Events open",
                    checked = config.blockFacebookReels,
                    onCheckedChange = { updateConfig(config.copy(blockFacebookReels = it)) }
                )
                HorizontalDivider(color = BorderGrey)
                ShieldSwitchRow(
                    title = "TikTok For You",
                    subtitle = "Blocks full infinite short-form stream",
                    checked = config.blockTikTokForYou,
                    onCheckedChange = { updateConfig(config.copy(blockTikTokForYou = it)) }
                )
            }
        }

        if (usageList.isNotEmpty()) {
            item {
                Text("Real App Usage Today", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
            items(usageList) { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CardGrey, RoundedCornerShape(12.dp))
                        .border(1.dp, BorderGrey, RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(entry.label, fontWeight = FontWeight.Medium)
                    Text("${entry.minutesToday}m", color = InkMuted)
                }
            }
        }
    }
}

@Composable
private fun ShieldSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = InkDark)
            Text(subtitle, fontSize = 12.sp, color = InkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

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
