package com.antydopamine.app

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * Tracks and enforces custom daily limits (0m = hard block, or N min/day)
 * strictly for the apps the user selected during onboarding.
 */
class AntyDopamineAccessibilityService : AccessibilityService() {

    private lateinit var store: RuleStore
    private val handler = Handler(Looper.getMainLooper())
    private var activeFeed: FeedKey? = null
    private var lastActionMs: Long = 0L
    private var lastToastMs: Long = 0L

    private val ticker = object : Runnable {
        override fun run() {
            val feed = activeFeed ?: return
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()

            val config = store.load()
            if (feed.app !in config.selectedApps) {
                stopTracking()
                return
            }

            val stillInFeed = if (root != null && pkg != null) detectFeed(pkg, root) else null
            if (stillInFeed != feed) {
                activeFeed = stillInFeed
                if (stillInFeed == null) return
            }

            val rule = config.feedRules[feed] ?: FeedLimitRule(0)
            val forcedByMode = store.isFeedBlockedByAnyActiveMode(feed, config)

            if (forcedByMode || rule.limitMinutes == 0) {
                enforceBlock(feed, forcedByMode)
                return
            }

            val updatedSeconds = store.addFeedSeconds(feed, 1)
            if (updatedSeconds >= rule.limitMinutes * 60) {
                enforceBlock(feed, false)
                return
            }

            handler.postDelayed(this, 1000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        store = RuleStore(applicationContext)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val root = rootInActiveWindow ?: return
        val detected = detectFeed(pkg, root)

        if (detected == null) {
            stopTracking()
            return
        }

        val config = store.load()
        if (!config.onboardingDone || detected.app !in config.selectedApps) {
            stopTracking()
            return
        }

        val rule = config.feedRules[detected] ?: FeedLimitRule(0)
        val forcedByMode = store.isFeedBlockedByAnyActiveMode(detected, config)

        if (forcedByMode || rule.isExhausted) {
            stopTracking()
            enforceBlock(detected, forcedByMode)
            return
        }

        if (activeFeed != detected) {
            stopTracking()
            activeFeed = detected
            handler.postDelayed(ticker, 1000L)
        }
    }

    private fun stopTracking() {
        activeFeed = null
        handler.removeCallbacks(ticker)
    }

    private fun enforceBlock(feed: FeedKey, fromFocusMode: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastActionMs < 650L) return
        lastActionMs = now

        store.incrementBlockedCount()

        if (now - lastToastMs > 4000L) {
            lastToastMs = now
            val msg = if (fromFocusMode) {
                "${feed.label} blocked by Focus Mode"
            } else {
                "${feed.label} daily limit reached"
            }
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }

        if (feed == FeedKey.TIKTOK || feed == FeedKey.X_FEED || feed == FeedKey.REDDIT_FEED) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun detectFeed(pkg: String, root: AccessibilityNodeInfo): FeedKey? = when (pkg) {
        "com.google.android.youtube" -> {
            if (hasAnyViewId(
                    root,
                    listOf(
                        "com.google.android.youtube:id/reel_watch_fragment_root",
                        "com.google.android.youtube:id/reel_player_page_container",
                        "com.google.android.youtube:id/reel_recycler",
                        "com.google.android.youtube:id/shorts_player_container",
                    )
                )
            ) FeedKey.YT_SHORTS else null
        }

        "com.instagram.android" -> {
            when {
                hasAnyViewId(
                    root,
                    listOf(
                        "com.instagram.android:id/clips_viewer_view_pager",
                        "com.instagram.android:id/clips_video_container",
                        "com.instagram.android:id/clips_swipe_refresh_container",
                    )
                ) -> FeedKey.IG_REELS

                hasAnyViewId(
                    root,
                    listOf(
                        "com.instagram.android:id/explore_grid",
                        "com.instagram.android:id/search_grid_container",
                    )
                ) -> FeedKey.IG_EXPLORE

                else -> null
            }
        }

        "com.facebook.katana" -> {
            if (hasAnyViewId(
                    root,
                    listOf(
                        "com.facebook.katana:id/fb_shorts_viewer_container",
                        "com.facebook.katana:id/reels_viewer_pager",
                    )
                )
            ) FeedKey.FB_REELS else null
        }

        "com.facebook.orca" -> {
            if (hasAnyViewId(
                    root,
                    listOf(
                        "com.facebook.orca:id/montage_viewer_pager",
                        "com.facebook.orca:id/stories_viewer_container",
                    )
                )
            ) FeedKey.MESSENGER_STORIES else null
        }

        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> FeedKey.TIKTOK
        "com.twitter.android" -> FeedKey.X_FEED
        "com.reddit.frontpage" -> FeedKey.REDDIT_FEED
        else -> null
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            val matches = root.findAccessibilityNodeInfosByViewId(id)
            if (!matches.isNullOrEmpty()) return true
        }
        return false
    }

    override fun onInterrupt() {
        stopTracking()
    }

    override fun onDestroy() {
        stopTracking()
        super.onDestroy()
    }
}
