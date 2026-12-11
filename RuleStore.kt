package com.antydopamine.app

import android.content.Context
import android.content.SharedPreferences

data class ShieldConfig(
    val blockYoutubeShorts: Boolean = true,
    val blockInstagramReels: Boolean = true,
    val blockInstagramExplore: Boolean = true,
    val blockFacebookReels: Boolean = true,
    val blockTikTokForYou: Boolean = true,
    val strictLockEnabled: Boolean = false,
    val dailyBudgetMinutes: Int = 120,
    val blockedTodayCount: Int = 0,
    val activeFocusEndsAtMs: Long = 0L,
)

class RuleStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("antydopamine_native_prefs", Context.MODE_PRIVATE)

    fun load(): ShieldConfig = ShieldConfig(
        blockYoutubeShorts = prefs.getBoolean("yt_shorts", true),
        blockInstagramReels = prefs.getBoolean("ig_reels", true),
        blockInstagramExplore = prefs.getBoolean("ig_explore", true),
        blockFacebookReels = prefs.getBoolean("fb_reels", true),
        blockTikTokForYou = prefs.getBoolean("tt_fyp", true),
        strictLockEnabled = prefs.getBoolean("strict_lock", false),
        dailyBudgetMinutes = prefs.getInt("daily_budget_min", 120),
        blockedTodayCount = prefs.getInt("blocked_today", 0),
        activeFocusEndsAtMs = prefs.getLong("focus_ends_at", 0L),
    )

    fun save(config: ShieldConfig) {
        prefs.edit()
            .putBoolean("yt_shorts", config.blockYoutubeShorts)
            .putBoolean("ig_reels", config.blockInstagramReels)
            .putBoolean("ig_explore", config.blockInstagramExplore)
            .putBoolean("fb_reels", config.blockFacebookReels)
            .putBoolean("tt_fyp", config.blockTikTokForYou)
            .putBoolean("strict_lock", config.strictLockEnabled)
            .putInt("daily_budget_min", config.dailyBudgetMinutes)
            .putInt("blocked_today", config.blockedTodayCount)
            .putLong("focus_ends_at", config.activeFocusEndsAtMs)
            .apply()
    }

    fun incrementBlockedCount() {
        val current = prefs.getInt("blocked_today", 0)
        prefs.edit().putInt("blocked_today", current + 1).apply()
    }
}
