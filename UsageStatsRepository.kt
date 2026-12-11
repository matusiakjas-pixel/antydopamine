package com.antydopamine.app

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.util.Calendar

data class AppUsageEntry(
    val packageName: String,
    val label: String,
    val minutesToday: Int,
)

class UsageStatsRepository(private val context: Context) {

    private val trackedPackages = mapOf(
        "com.google.android.youtube" to "YouTube",
        "com.instagram.android" to "Instagram",
        "com.facebook.katana" to "Facebook",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.twitter.android" to "X",
        "com.reddit.frontpage" to "Reddit",
    )

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getTodayUsage(): List<AppUsageEntry> {
        if (!hasUsagePermission()) return emptyList()

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val stats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            cal.timeInMillis,
            System.currentTimeMillis()
        ) ?: return emptyList()

        val totalsByLabel = mutableMapOf<String, Pair<String, Long>>()
        for (stat in stats) {
            val label = trackedPackages[stat.packageName] ?: continue
            val prev = totalsByLabel[label]?.second ?: 0L
            totalsByLabel[label] = stat.packageName to (prev + stat.totalTimeInForeground)
        }

        return totalsByLabel.entries
            .map { (label, pair) ->
                AppUsageEntry(
                    packageName = pair.first,
                    label = label,
                    minutesToday = (pair.second / 60_000L).toInt()
                )
            }
            .sortedByDescending { it.minutesToday }
    }
}
