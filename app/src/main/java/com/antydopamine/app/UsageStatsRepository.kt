package com.antydopamine.app

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.util.Calendar

data class AppUsageEntry(
    val app: TrackedApp,
    val label: String,
    val minutesToday: Int,
)

class UsageStatsRepository(private val context: Context) {

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getTodayUsage(selectedApps: Set<TrackedApp>): List<AppUsageEntry> {
        if (!hasUsagePermission() || selectedApps.isEmpty()) return emptyList()

        val packageToApp = mutableMapOf<String, TrackedApp>()
        for (app in selectedApps) {
            for (pkg in app.packages) {
                packageToApp[pkg] = app
            }
        }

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

        val totalsByApp = mutableMapOf<TrackedApp, Long>()
        for (stat in stats) {
            val app = packageToApp[stat.packageName] ?: continue
            totalsByApp[app] = (totalsByApp[app] ?: 0L) + stat.totalTimeInForeground
        }

        return selectedApps
            .map { app ->
                AppUsageEntry(
                    app = app,
                    label = app.label,
                    minutesToday = ((totalsByApp[app] ?: 0L) / 60_000L).toInt()
                )
            }
            .sortedByDescending { it.minutesToday }
    }
}
