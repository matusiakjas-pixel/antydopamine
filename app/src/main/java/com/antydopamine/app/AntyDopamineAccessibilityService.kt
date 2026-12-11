package com.antydopamine.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Surgically blocks YouTube Shorts, Instagram Reels, Facebook Reels, and TikTok For You
 * by inspecting Android Accessibility view IDs — leaving YouTube long-form, search,
 * Instagram Direct Messages, and Messenger completely accessible.
 */
class AntyDopamineAccessibilityService : AccessibilityService() {

    private lateinit var store: RuleStore
    private var lastActionTimestampMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = RuleStore(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val root = rootInActiveWindow ?: return
        val now = System.currentTimeMillis()

        // Throttle back navigation so Android UI settles smoothly
        if (now - lastActionTimestampMs < 650L) return

        val config = store.load()
        val focusModeActive = config.activeFocusEndsAtMs > now

        val shouldBlock = when (pkg) {
            "com.google.android.youtube" -> {
                (config.blockYoutubeShorts || focusModeActive) && hasAnyViewId(
                    root,
                    listOf(
                        "com.google.android.youtube:id/reel_watch_fragment_root",
                        "com.google.android.youtube:id/reel_player_page_container",
                        "com.google.android.youtube:id/reel_recycler",
                        "com.google.android.youtube:id/shorts_player_container",
                    )
                )
            }

            "com.instagram.android" -> {
                val inReels = (config.blockInstagramReels || focusModeActive) && hasAnyViewId(
                    root,
                    listOf(
                        "com.instagram.android:id/clips_viewer_view_pager",
                        "com.instagram.android:id/clips_video_container",
                        "com.instagram.android:id/clips_swipe_refresh_container",
                    )
                )
                val inExplore = (config.blockInstagramExplore || focusModeActive) && hasAnyViewId(
                    root,
                    listOf(
                        "com.instagram.android:id/explore_grid",
                        "com.instagram.android:id/search_grid_container",
                    )
                )
                inReels || inExplore
            }

            "com.facebook.katana" -> {
                (config.blockFacebookReels || focusModeActive) && hasAnyViewId(
                    root,
                    listOf(
                        "com.facebook.katana:id/fb_shorts_viewer_container",
                        "com.facebook.katana:id/reels_viewer_pager",
                    )
                )
            }

            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> {
                config.blockTikTokForYou || focusModeActive
            }

            else -> false
        }

        if (shouldBlock) {
            lastActionTimestampMs = now
            store.incrementBlockedCount()
            // Exit the short-form player back to safe screen (or Home for full-feed TikTok)
            if (pkg == "com.zhiliaoapp.musically" || pkg == "com.ss.android.ugc.trill") {
                performGlobalAction(GLOBAL_ACTION_HOME)
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
        }
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            val matches = root.findAccessibilityNodeInfosByViewId(id)
            if (!matches.isNullOrEmpty()) {
                return true
            }
        }
        return false
    }

    override fun onInterrupt() {
        // No-op
    }
}
