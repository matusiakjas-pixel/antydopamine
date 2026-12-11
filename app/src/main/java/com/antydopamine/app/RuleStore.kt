package com.antydopamine.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

enum class TrackedApp(val id: String, val label: String, val packages: List<String>) {
    INSTAGRAM("instagram", "Instagram", listOf("com.instagram.android")),
    TIKTOK("tiktok", "TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
    FACEBOOK("facebook", "Facebook", listOf("com.facebook.katana")),
    MESSENGER("messenger", "Messenger", listOf("com.facebook.orca")),
    YOUTUBE("youtube", "YouTube", listOf("com.google.android.youtube")),
    X("x", "X", listOf("com.twitter.android")),
    REDDIT("reddit", "Reddit", listOf("com.reddit.frontpage")),
}

enum class FeedKey(
    val id: String,
    val app: TrackedApp,
    val label: String,
    val keepsOpen: String,
) {
    IG_REELS("ig_reels", TrackedApp.INSTAGRAM, "Instagram Reels", "DMs"),
    IG_EXPLORE("ig_explore", TrackedApp.INSTAGRAM, "Instagram Explore", "Search"),
    TIKTOK("tiktok", TrackedApp.TIKTOK, "TikTok", "Full feed"),
    FB_REELS("fb_reels", TrackedApp.FACEBOOK, "Facebook Reels", "Events"),
    MESSENGER_STORIES("msg_stories", TrackedApp.MESSENGER, "Messenger Stories", "Chats"),
    YT_SHORTS("yt_shorts", TrackedApp.YOUTUBE, "YouTube Shorts", "Long-form"),
    X_FEED("x_feed", TrackedApp.X, "X Feed", "Messages"),
    REDDIT_FEED("reddit_feed", TrackedApp.REDDIT, "Reddit Feed", "Search"),
}

data class FeedLimitRule(
    val limitMinutes: Int = 0, // 0 = hard block, >0 = daily allowance in minutes
    val usedSecondsToday: Int = 0,
) {
    val usedMinutes: Int get() = usedSecondsToday / 60
    val isExhausted: Boolean get() = limitMinutes == 0 || usedSecondsToday >= limitMinutes * 60
}

data class FocusModeConfig(
    val id: String,
    val name: String,
    val durationMinutes: Int,
    val strictLock: Boolean,
    val scheduleEnabled: Boolean,
    val startHour: Int,
    val endHour: Int,
    val blockedFeeds: Set<FeedKey>,
    val isCustom: Boolean = false,
)

data class ShieldConfig(
    val onboardingDone: Boolean = false,
    val selectedApps: Set<TrackedApp> = emptySet(),
    val feedRules: Map<FeedKey, FeedLimitRule> = defaultFeedRules(),
    val focusModes: List<FocusModeConfig> = defaultFocusModes(),
    val strictLockEnabled: Boolean = false,
    val darkTheme: Boolean = false,
    val dailyBudgetMinutes: Int = 120,
    val blockedTodayCount: Int = 0,
    val focusedMinutesToday: Int = 0,
    val activeModeId: String? = null,
    val activeFocusEndsAtMs: Long = 0L,
    val activeFocusStrict: Boolean = false,
) {
    val activeFeeds: List<FeedKey>
        get() = FeedKey.entries.filter { it.app in selectedApps }
}

fun defaultFeedRules(): Map<FeedKey, FeedLimitRule> = mapOf(
    FeedKey.IG_REELS to FeedLimitRule(limitMinutes = 0),
    FeedKey.IG_EXPLORE to FeedLimitRule(limitMinutes = 10),
    FeedKey.TIKTOK to FeedLimitRule(limitMinutes = 15),
    FeedKey.FB_REELS to FeedLimitRule(limitMinutes = 0),
    FeedKey.MESSENGER_STORIES to FeedLimitRule(limitMinutes = 0),
    FeedKey.YT_SHORTS to FeedLimitRule(limitMinutes = 0),
    FeedKey.X_FEED to FeedLimitRule(limitMinutes = 15),
    FeedKey.REDDIT_FEED to FeedLimitRule(limitMinutes = 15),
)

fun defaultFocusModes(): List<FocusModeConfig> = listOf(
    FocusModeConfig(
        id = "deep_work",
        name = "Deep Work",
        durationMinutes = 60,
        strictLock = true,
        scheduleEnabled = false,
        startHour = 9,
        endHour = 12,
        blockedFeeds = FeedKey.entries.toSet(),
    ),
    FocusModeConfig(
        id = "study",
        name = "Study",
        durationMinutes = 45,
        strictLock = false,
        scheduleEnabled = false,
        startHour = 14,
        endHour = 16,
        blockedFeeds = FeedKey.entries.toSet(),
    ),
    FocusModeConfig(
        id = "night",
        name = "Night",
        durationMinutes = 90,
        strictLock = true,
        scheduleEnabled = true,
        startHour = 22,
        endHour = 7,
        blockedFeeds = FeedKey.entries.toSet(),
    ),
)

class RuleStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("antydopamine_native_v3", Context.MODE_PRIVATE)

    private fun currentDayStamp(): String {
        val cal = Calendar.getInstance()
        return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
    }

    private fun ensureDayFresh() {
        val today = currentDayStamp()
        val storedDay = prefs.getString("day_stamp", null)
        if (storedDay != today) {
            val editor = prefs.edit().putString("day_stamp", today)
            editor.putInt("blocked_today", 0)
            editor.putInt("focused_today", 0)
            for (key in FeedKey.entries) {
                editor.putInt("used_sec_${key.id}", 0)
            }
            editor.apply()
        }
    }

    fun load(): ShieldConfig {
        ensureDayFresh()
        val defaults = defaultFeedRules()
        val rules = FeedKey.entries.associateWith { key ->
            val defLimit = defaults[key]?.limitMinutes ?: 0
            FeedLimitRule(
                limitMinutes = prefs.getInt("limit_min_${key.id}", defLimit),
                usedSecondsToday = prefs.getInt("used_sec_${key.id}", 0),
            )
        }
        val selectedRaw = prefs.getStringSet("selected_apps", null)
        val selectedApps = selectedRaw
            ?.mapNotNull { id -> TrackedApp.entries.firstOrNull { it.id == id } }
            ?.toSet()
            ?: emptySet()

        val onboardingDone = prefs.getBoolean("onboarding_done", false) && selectedApps.isNotEmpty()
        val modes = loadModes()
        val endsAt = prefs.getLong("focus_ends_at", 0L)
        val activeId = if (endsAt > System.currentTimeMillis()) {
            prefs.getString("active_mode_id", null)
        } else {
            null
        }
        return ShieldConfig(
            onboardingDone = onboardingDone,
            selectedApps = selectedApps,
            feedRules = rules,
            focusModes = modes,
            strictLockEnabled = prefs.getBoolean("strict_lock", false),
            darkTheme = prefs.getBoolean("dark_theme", false),
            dailyBudgetMinutes = prefs.getInt("daily_budget_min", 120),
            blockedTodayCount = prefs.getInt("blocked_today", 0),
            focusedMinutesToday = prefs.getInt("focused_today", 0),
            activeModeId = activeId,
            activeFocusEndsAtMs = if (activeId != null) endsAt else 0L,
            activeFocusStrict = prefs.getBoolean("active_focus_strict", false),
        )
    }

    fun save(config: ShieldConfig) {
        ensureDayFresh()
        val editor = prefs.edit()
            .putBoolean("onboarding_done", config.onboardingDone)
            .putStringSet("selected_apps", config.selectedApps.map { it.id }.toSet())
            .putBoolean("strict_lock", config.strictLockEnabled)
            .putBoolean("dark_theme", config.darkTheme)
            .putInt("daily_budget_min", config.dailyBudgetMinutes)
            .putInt("blocked_today", config.blockedTodayCount)
            .putInt("focused_today", config.focusedMinutesToday)
            .putString("active_mode_id", config.activeModeId)
            .putLong("focus_ends_at", config.activeFocusEndsAtMs)
            .putBoolean("active_focus_strict", config.activeFocusStrict)
            .putString("focus_modes_json", serializeModes(config.focusModes))

        for ((key, rule) in config.feedRules) {
            editor.putInt("limit_min_${key.id}", rule.limitMinutes)
            editor.putInt("used_sec_${key.id}", rule.usedSecondsToday)
        }
        editor.apply()
    }

    fun addFeedSeconds(key: FeedKey, deltaSeconds: Int): Int {
        ensureDayFresh()
        val next = prefs.getInt("used_sec_${key.id}", 0) + deltaSeconds
        prefs.edit().putInt("used_sec_${key.id}", next).apply()
        return next
    }

    fun incrementBlockedCount() {
        ensureDayFresh()
        val current = prefs.getInt("blocked_today", 0)
        prefs.edit().putInt("blocked_today", current + 1).apply()
    }

    fun isFeedBlockedByAnyActiveMode(key: FeedKey, config: ShieldConfig): Boolean {
        if (key.app !in config.selectedApps) return false
        val now = System.currentTimeMillis()
        if (config.activeFocusEndsAtMs > now && config.activeModeId != null) {
            val activeMode = config.focusModes.firstOrNull { it.id == config.activeModeId }
            if (activeMode == null || key in activeMode.blockedFeeds) {
                return true
            }
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        for (mode in config.focusModes) {
            if (!mode.scheduleEnabled || key !in mode.blockedFeeds) continue
            val inWindow = if (mode.startHour <= mode.endHour) {
                hour in mode.startHour until mode.endHour
            } else {
                hour >= mode.startHour || hour < mode.endHour
            }
            if (inWindow) return true
        }
        return false
    }

    private fun serializeModes(modes: List<FocusModeConfig>): String {
        val arr = JSONArray()
        for (m in modes) {
            val obj = JSONObject()
            obj.put("id", m.id)
            obj.put("name", m.name)
            obj.put("dur", m.durationMinutes)
            obj.put("strict", m.strictLock)
            obj.put("sched", m.scheduleEnabled)
            obj.put("sh", m.startHour)
            obj.put("eh", m.endHour)
            obj.put("custom", m.isCustom)
            val feedsArr = JSONArray()
            for (f in m.blockedFeeds) feedsArr.put(f.id)
            obj.put("feeds", feedsArr)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun loadModes(): List<FocusModeConfig> {
        val raw = prefs.getString("focus_modes_json", null) ?: return defaultFocusModes()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<FocusModeConfig>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val feedsArr = obj.optJSONArray("feeds")
                val feeds = mutableSetOf<FeedKey>()
                if (feedsArr != null) {
                    for (j in 0 until feedsArr.length()) {
                        val id = feedsArr.optString(j)
                        FeedKey.entries.firstOrNull { it.id == id }?.let { feeds.add(it) }
                    }
                }
                list.add(
                    FocusModeConfig(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        durationMinutes = obj.optInt("dur", 45),
                        strictLock = obj.optBoolean("strict", false),
                        scheduleEnabled = obj.optBoolean("sched", false),
                        startHour = obj.optInt("sh", 9),
                        endHour = obj.optInt("eh", 12),
                        blockedFeeds = feeds,
                        isCustom = obj.optBoolean("custom", false),
                    )
                )
            }
            if (list.isEmpty()) defaultFocusModes() else list
        } catch (_: Exception) {
            defaultFocusModes()
        }
    }
}
