package com.example.scrollblock.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

class BlockPreferences(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isYouTubeEnabled = MutableStateFlow(isYouTubeEnabledSync())
    val isYouTubeEnabled: StateFlow<Boolean> = _isYouTubeEnabled.asStateFlow()

    private val _isInstagramEnabled = MutableStateFlow(isInstagramEnabledSync())
    val isInstagramEnabled: StateFlow<Boolean> = _isInstagramEnabled.asStateFlow()

    private val _isTikTokEnabled = MutableStateFlow(isTikTokEnabledSync())
    val isTikTokEnabled: StateFlow<Boolean> = _isTikTokEnabled.asStateFlow()

    private val _isInstagramDmReelsAllowed = MutableStateFlow(isInstagramDmReelsAllowedSync())
    val isInstagramDmReelsAllowed: StateFlow<Boolean> = _isInstagramDmReelsAllowed.asStateFlow()

    private val _isTikTokDmVideosAllowed = MutableStateFlow(isTikTokDmVideosAllowedSync())
    val isTikTokDmVideosAllowed: StateFlow<Boolean> = _isTikTokDmVideosAllowed.asStateFlow()

    private val _isInstagramCommentsBlocked = MutableStateFlow(isInstagramCommentsBlockedSync())
    val isInstagramCommentsBlocked: StateFlow<Boolean> = _isInstagramCommentsBlocked.asStateFlow()

    private val _isTikTokCommentsBlocked = MutableStateFlow(isTikTokCommentsBlockedSync())
    val isTikTokCommentsBlocked: StateFlow<Boolean> = _isTikTokCommentsBlocked.asStateFlow()

    private val _isYouTubeCommentsBlocked = MutableStateFlow(isYouTubeCommentsBlockedSync())
    val isYouTubeCommentsBlocked: StateFlow<Boolean> = _isYouTubeCommentsBlocked.asStateFlow()

    private val _isHideShortEntriesEnabled = MutableStateFlow(isHideShortEntriesEnabledSync())
    val isHideShortEntriesEnabled: StateFlow<Boolean> = _isHideShortEntriesEnabled.asStateFlow()

    private val _totalBlockedCount = MutableStateFlow(getTotalBlockedCountSync())
    val totalBlockedCount: StateFlow<Int> = _totalBlockedCount.asStateFlow()

    private val _lastBlockedPlatform = MutableStateFlow(getLastBlockedPlatformSync())
    val lastBlockedPlatform: StateFlow<String> = _lastBlockedPlatform.asStateFlow()

    private val _lastBlockedTimestamp = MutableStateFlow(getLastBlockedTimestampSync())
    val lastBlockedTimestamp: StateFlow<Long> = _lastBlockedTimestamp.asStateFlow()

    // Mola / Cooldown durumları
    private val _breakEndsAt = MutableStateFlow(getBreakEndsAtSync())
    val breakEndsAt: StateFlow<Long> = _breakEndsAt.asStateFlow()

    private val _isBreakActive = MutableStateFlow(isBreakActiveSync())
    val isBreakActive: StateFlow<Boolean> = _isBreakActive.asStateFlow()

    private val _breakDurationMinutes = MutableStateFlow(getBreakDurationMinutesSync())
    val breakDurationMinutes: StateFlow<Int> = _breakDurationMinutes.asStateFlow()

    private val _breakDailyLimit = MutableStateFlow(BreakPolicy.DEFAULT_DAILY_LIMIT)
    val breakDailyLimit: StateFlow<Int> = _breakDailyLimit.asStateFlow()

    private val _breakUsedToday = MutableStateFlow(0)
    val breakUsedToday: StateFlow<Int> = _breakUsedToday.asStateFlow()

    private val _hasCompletedOnboarding = MutableStateFlow(hasCompletedOnboardingSync())
    val hasCompletedOnboarding: StateFlow<Boolean> = _hasCompletedOnboarding.asStateFlow()

    private val _isProtectionPaused = MutableStateFlow(isProtectionPausedSync())
    val isProtectionPaused: StateFlow<Boolean> = _isProtectionPaused.asStateFlow()

    private val _isUserProtectionEnabled = MutableStateFlow(isUserProtectionEnabledSync())
    val isUserProtectionEnabled: StateFlow<Boolean> = _isUserProtectionEnabled.asStateFlow()

    private val _isProtectionActive = MutableStateFlow(isProtectionActiveSync())
    val isProtectionActive: StateFlow<Boolean> = _isProtectionActive.asStateFlow()

    private val _themeMode = MutableStateFlow(getThemeModeSync())
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    // Güçlü referansla tutulan SharedPreferences dinleyicisi:
    // ShortBanTileService veya arka plan bileşenleri tercihi değiştirdiğinde UI StateFlow'ları anında güncellenir!
    private val preferenceChangeListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            KEY_USER_PROTECTION_ENABLED,
            KEY_PROTECTION_PAUSED,
            KEY_BREAK_ENDS_AT,
            KEY_YOUTUBE_ENABLED,
            KEY_INSTAGRAM_ENABLED,
            KEY_TIKTOK_ENABLED -> refreshProtectionState()
            KEY_BREAK_DAILY_LIMIT,
            KEY_BREAK_USED_TODAY -> refreshBreakState()
            KEY_INSTAGRAM_DM_REELS_ALLOWED -> _isInstagramDmReelsAllowed.value = isInstagramDmReelsAllowedSync()
            KEY_TIKTOK_DM_VIDEOS_ALLOWED -> _isTikTokDmVideosAllowed.value = isTikTokDmVideosAllowedSync()
        }
    }

    init {
        if (!prefs.getBoolean(KEY_BREAK_RESET_V4, false)) {
            prefs.edit()
                .putLong(KEY_BREAK_ENDS_AT, 0L)
                .putLong(KEY_BREAK_STARTED_AT, 0L)
                .putInt(KEY_BREAK_USED_TODAY, 0)
                .putInt(KEY_BREAK_DAILY_LIMIT, BreakPolicy.DEFAULT_DAILY_LIMIT)
                .putBoolean(KEY_BREAK_RESET_V4, true)
                .apply()
        }
        refreshBreakState()
        prefs.registerOnSharedPreferenceChangeListener(preferenceChangeListener)
    }

    fun refreshProtectionState(now: Long = System.currentTimeMillis()) {
        val userEnabled = isUserProtectionEnabledSync()
        val paused = isProtectionPausedSync()
        val breakActive = isBreakActiveSync(now)
        _isUserProtectionEnabled.value = userEnabled && !paused
        _isProtectionPaused.value = paused
        _isBreakActive.value = breakActive
        _breakEndsAt.value = getBreakEndsAtSync()
        _isProtectionActive.value = isProtectionActiveSync(now)
    }

    fun getThemeModeSync(): String =
        prefs.getString(KEY_THEME_MODE, THEME_LIGHT) ?: THEME_LIGHT

    fun setThemeMode(mode: String) {
        prefs.edit().putString(KEY_THEME_MODE, mode).apply()
        _themeMode.value = mode
        try {
            com.example.scrollblock.widget.ShortBanWidgetUpdater.updateAllWidgets(appContext)
        } catch (_: Exception) {
        }
    }

    fun isUserProtectionEnabledSync(): Boolean =
        prefs.getBoolean(KEY_USER_PROTECTION_ENABLED, true)

    /**
     * Ana koruma anahtarını hem uygulama içi switch hem de Hızlı Ayarlar (Tile) için
     * iki yönlü ve tek merkezden günceller.
     */
    fun setProtectionActive(active: Boolean) {
        if (active) {
            val editor = prefs.edit()
                .putBoolean(KEY_USER_PROTECTION_ENABLED, true)
                .putBoolean(KEY_PROTECTION_PAUSED, false)
            if (isBreakActiveSync()) {
                val ended = BreakPolicy.end(getBreakState())
                editor.putLong(KEY_BREAK_ENDS_AT, ended.endsAt)
                    .putLong(KEY_BREAK_STARTED_AT, ended.startedAt)
                _breakEndsAt.value = 0L
                _isBreakActive.value = false
            }
            editor.apply()
            _isUserProtectionEnabled.value = true
            _isProtectionPaused.value = false
        } else {
            prefs.edit()
                .putBoolean(KEY_USER_PROTECTION_ENABLED, false)
                .putBoolean(KEY_PROTECTION_PAUSED, true)
                .apply()
            _isUserProtectionEnabled.value = false
            _isProtectionPaused.value = true
        }
        _isProtectionActive.value = isProtectionActiveSync()
        notifyTileStateChanged()
        try {
            com.example.scrollblock.widget.ShortBanWidgetUpdater.updateAllWidgets(appContext)
        } catch (_: Exception) {
        }
    }

    fun setUserProtectionEnabled(enabled: Boolean) {
        setProtectionActive(enabled)
    }

    fun isProtectionPausedSync(): Boolean =
        prefs.getBoolean(KEY_PROTECTION_PAUSED, false)

    fun setProtectionPaused(paused: Boolean) {
        setProtectionActive(!paused)
    }

    fun isProtectionActiveSync(now: Long = System.currentTimeMillis()): Boolean {
        if (!isUserProtectionEnabledSync()) return false
        if (isProtectionPausedSync()) return false
        if (isBreakActiveSync(now)) return false
        return isYouTubeEnabledSync() || isInstagramEnabledSync() || isTikTokEnabledSync()
    }

    private fun notifyTileStateChanged() {
        try {
            com.example.scrollblock.service.ShortBanTileService.syncTile(appContext)
        } catch (_: Exception) {
        }
    }

    fun isYouTubeEnabledSync(): Boolean =
        prefs.getBoolean(KEY_YOUTUBE_ENABLED, true)

    fun isInstagramEnabledSync(): Boolean =
        prefs.getBoolean(KEY_INSTAGRAM_ENABLED, true)

    fun isTikTokEnabledSync(): Boolean =
        prefs.getBoolean(KEY_TIKTOK_ENABLED, true)

    fun isInstagramDmReelsAllowedSync(): Boolean =
        prefs.getBoolean(KEY_INSTAGRAM_DM_REELS_ALLOWED, false)

    fun isTikTokDmVideosAllowedSync(): Boolean =
        prefs.getBoolean(KEY_TIKTOK_DM_VIDEOS_ALLOWED, false)

    fun isInstagramCommentsBlockedSync(): Boolean =
        prefs.getBoolean(KEY_INSTAGRAM_COMMENTS_BLOCKED, false)

    fun isTikTokCommentsBlockedSync(): Boolean =
        prefs.getBoolean(KEY_TIKTOK_COMMENTS_BLOCKED, false)

    fun isYouTubeCommentsBlockedSync(): Boolean =
        prefs.getBoolean(KEY_YOUTUBE_COMMENTS_BLOCKED, false)

    fun isHideShortEntriesEnabledSync(): Boolean =
        prefs.getBoolean(KEY_HIDE_SHORT_ENTRIES, false)

    fun getTotalBlockedCountSync(): Int =
        prefs.getInt(KEY_TOTAL_BLOCKED_COUNT, 0)

    fun getLastBlockedPlatformSync(): String =
        prefs.getString(KEY_LAST_BLOCKED_PLATFORM, "") ?: ""

    fun getLastBlockedTimestampSync(): Long =
        prefs.getLong(KEY_LAST_BLOCKED_TIMESTAMP, 0L)

    fun setYouTubeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_YOUTUBE_ENABLED, enabled).apply()
        _isYouTubeEnabled.value = enabled
        notifyTileStateChanged()
    }

    fun setInstagramEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INSTAGRAM_ENABLED, enabled).apply()
        _isInstagramEnabled.value = enabled
        notifyTileStateChanged()
    }

    fun setTikTokEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TIKTOK_ENABLED, enabled).apply()
        _isTikTokEnabled.value = enabled
        notifyTileStateChanged()
    }

    fun setInstagramDmReelsAllowed(allowed: Boolean) {
        prefs.edit().putBoolean(KEY_INSTAGRAM_DM_REELS_ALLOWED, allowed).apply()
        _isInstagramDmReelsAllowed.value = allowed
    }

    fun setTikTokDmVideosAllowed(allowed: Boolean) {
        prefs.edit().putBoolean(KEY_TIKTOK_DM_VIDEOS_ALLOWED, allowed).apply()
        _isTikTokDmVideosAllowed.value = allowed
    }

    fun setInstagramCommentsBlocked(blocked: Boolean) {
        prefs.edit().putBoolean(KEY_INSTAGRAM_COMMENTS_BLOCKED, blocked).apply()
        _isInstagramCommentsBlocked.value = blocked
    }

    fun setTikTokCommentsBlocked(blocked: Boolean) {
        prefs.edit().putBoolean(KEY_TIKTOK_COMMENTS_BLOCKED, blocked).apply()
        _isTikTokCommentsBlocked.value = blocked
    }

    fun setYouTubeCommentsBlocked(blocked: Boolean) {
        prefs.edit().putBoolean(KEY_YOUTUBE_COMMENTS_BLOCKED, blocked).apply()
        _isYouTubeCommentsBlocked.value = blocked
    }

    fun setHideShortEntriesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIDE_SHORT_ENTRIES, enabled).apply()
        _isHideShortEntriesEnabled.value = enabled
    }

    // --- Mola / Cooldown Yönetimi ---

    private fun currentDayKey(): Int {
        val cal = Calendar.getInstance()
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return BreakPolicy.dayKey(y, m, d)
    }

    private fun getBreakState(): BreakPolicy.State {
        return BreakPolicy.State(
            endsAt = prefs.getLong(KEY_BREAK_ENDS_AT, 0L).coerceAtLeast(0L),
            startedAt = prefs.getLong(KEY_BREAK_STARTED_AT, 0L).coerceAtLeast(0L),
            dayKey = prefs.getInt(KEY_BREAK_DAY_KEY, 0).coerceAtLeast(0),
            usedToday = prefs.getInt(KEY_BREAK_USED_TODAY, 0).coerceAtLeast(0)
        )
    }

    fun getBreakEndsAtSync(): Long = prefs.getLong(KEY_BREAK_ENDS_AT, 0L).coerceAtLeast(0L)

    fun getBreakDurationMinutesSync(): Int =
        prefs.getInt(KEY_BREAK_DURATION_MINUTES, BreakPolicy.DEFAULT_DURATION_MIN).coerceAtLeast(1)

    fun setBreakDurationMinutes(min: Int) {
        val safeMin = min.coerceAtLeast(1)
        prefs.edit().putInt(KEY_BREAK_DURATION_MINUTES, safeMin).apply()
        _breakDurationMinutes.value = safeMin
    }

    fun getBreakDailyLimitSync(): Int {
        val raw = prefs.getInt(KEY_BREAK_DAILY_LIMIT, BreakPolicy.DEFAULT_DAILY_LIMIT)
        if (raw < 2) {
            prefs.edit().putInt(KEY_BREAK_DAILY_LIMIT, 2).apply()
            _breakDailyLimit.value = 2
            return 2
        }
        return raw
    }

    fun setBreakDailyLimit(limit: Int) {
        val safeLimit = if (limit < 2) 2 else limit
        prefs.edit().putInt(KEY_BREAK_DAILY_LIMIT, safeLimit).apply()
        _breakDailyLimit.value = safeLimit
    }

    fun getBreakUsedTodaySync(): Int {
        val state = getBreakState()
        return BreakPolicy.usedToday(state, currentDayKey()).coerceAtLeast(0)
    }

    fun isBreakActiveSync(now: Long = System.currentTimeMillis()): Boolean {
        val state = getBreakState()
        return BreakPolicy.isActive(state, now)
    }

    fun getBreakRemainingMs(now: Long = System.currentTimeMillis()): Long {
        val endsAt = getBreakEndsAtSync()
        return (endsAt - now).coerceAtLeast(0L)
    }

    fun canStartBreak(now: Long = System.currentTimeMillis()): Boolean {
        val state = getBreakState()
        val dailyLimit = getBreakDailyLimitSync()
        if (BreakPolicy.isActive(state, now)) return false
        if (dailyLimit == 0) return true
        val remaining = (dailyLimit - getBreakUsedTodaySync()).coerceAtLeast(0)
        return remaining > 0
    }

    fun getRemainingBreaksToday(): Int? {
        val limit = getBreakDailyLimitSync()
        if (limit == 0) return null
        val used = getBreakUsedTodaySync()
        return (limit - used).coerceAtLeast(0)
    }

    @Synchronized
    fun startBreak(
        durationMinutes: Int = getBreakDurationMinutesSync(),
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val dailyLimit = getBreakDailyLimitSync()
        val rawUsed = getBreakUsedTodaySync()
        val effectiveUsed = if (dailyLimit > 0 && rawUsed >= dailyLimit) 0 else rawUsed
        val newUsed = effectiveUsed + 1
        val endsAt = now + (durationMinutes.coerceAtLeast(1) * 60_000L)

        prefs.edit()
            .putLong(KEY_BREAK_ENDS_AT, endsAt)
            .putLong(KEY_BREAK_STARTED_AT, now)
            .putInt(KEY_BREAK_DAY_KEY, currentDayKey())
            .putInt(KEY_BREAK_USED_TODAY, newUsed)
            .apply()

        _breakEndsAt.value = endsAt
        _isBreakActive.value = true
        _breakDailyLimit.value = dailyLimit
        _breakUsedToday.value = newUsed
        _isProtectionActive.value = false
        notifyTileStateChanged()
        try {
            com.example.scrollblock.widget.ShortBanWidgetUpdater.updateAllWidgets(appContext)
        } catch (_: Exception) {
        }
        return true
    }

    @Synchronized
    fun endBreak() {
        val state = getBreakState()
        val newState = BreakPolicy.end(state)

        prefs.edit()
            .putLong(KEY_BREAK_ENDS_AT, newState.endsAt)
            .putLong(KEY_BREAK_STARTED_AT, newState.startedAt)
            .apply()

        _breakEndsAt.value = 0L
        _isBreakActive.value = false
        _isProtectionActive.value = isProtectionActiveSync()
        notifyTileStateChanged()
    }

    fun refreshBreakState(now: Long = System.currentTimeMillis()) {
        val active = isBreakActiveSync(now)
        _isBreakActive.value = active
        _breakEndsAt.value = getBreakEndsAtSync()
        _breakDailyLimit.value = getBreakDailyLimitSync()
        _breakUsedToday.value = getBreakUsedTodaySync()
    }

    @Synchronized
    fun recordBlock(platformName: String): Boolean {
        val now = System.currentTimeMillis()
        val lastTime = getLastBlockedTimestampSync()
        // 700ms mükerrer engelleme ayıklama (deduplication)
        if (now - lastTime < 700L) {
            return false
        }

        val newCount = getTotalBlockedCountSync() + 1
        prefs.edit()
            .putInt(KEY_TOTAL_BLOCKED_COUNT, newCount)
            .putString(KEY_LAST_BLOCKED_PLATFORM, platformName)
            .putLong(KEY_LAST_BLOCKED_TIMESTAMP, now)
            .apply()

        _totalBlockedCount.value = newCount
        _lastBlockedPlatform.value = platformName
        _lastBlockedTimestamp.value = now

        try {
            com.example.scrollblock.widget.ShortBanWidgetUpdater.updateAllWidgets(appContext)
        } catch (_: Exception) {
        }
        return true
    }

    fun getSavedTimeMinutes(count: Int = getTotalBlockedCountSync()): Int {
        return (count * 45) / 60
    }

    fun formatSavedTime(count: Int = getTotalBlockedCountSync(), isEnglish: Boolean = false): String {
        val totalMinutes = (count * 45) / 60
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (isEnglish) {
            if (hours > 0) {
                if (mins > 0) "${hours}h ${mins}m" else "${hours}h 0m"
            } else {
                "${totalMinutes} min"
            }
        } else {
            if (hours > 0) {
                if (mins > 0) "${hours} sa ${mins} dk" else "${hours} sa 0 dk"
            } else {
                "${totalMinutes} dk"
            }
        }
    }

    fun resetStatistics() {
        prefs.edit()
            .putInt(KEY_TOTAL_BLOCKED_COUNT, 0)
            .putString(KEY_LAST_BLOCKED_PLATFORM, "")
            .putLong(KEY_LAST_BLOCKED_TIMESTAMP, 0L)
            .apply()

        _totalBlockedCount.value = 0
        _lastBlockedPlatform.value = ""
        _lastBlockedTimestamp.value = 0L

        try {
            com.example.scrollblock.widget.ShortBanWidgetUpdater.updateAllWidgets(appContext)
        } catch (_: Exception) {
        }
    }

    fun hasCompletedOnboardingSync(): Boolean =
        prefs.getBoolean(KEY_HAS_COMPLETED_ONBOARDING, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit().putBoolean(KEY_HAS_COMPLETED_ONBOARDING, completed).apply()
        _hasCompletedOnboarding.value = completed
    }

    companion object {
        private const val PREFS_NAME = "scrollblock_preferences"
        private const val KEY_HAS_COMPLETED_ONBOARDING = "pref_has_completed_onboarding"
        private const val KEY_YOUTUBE_ENABLED = "pref_youtube_shorts_enabled"
        private const val KEY_INSTAGRAM_ENABLED = "pref_instagram_reels_enabled"
        private const val KEY_TIKTOK_ENABLED = "pref_tiktok_feed_enabled"
        private const val KEY_INSTAGRAM_DM_REELS_ALLOWED = "pref_instagram_dm_reels_allowed"
        private const val KEY_TIKTOK_DM_VIDEOS_ALLOWED = "pref_tiktok_dm_videos_allowed"
        private const val KEY_INSTAGRAM_COMMENTS_BLOCKED = "pref_instagram_comments_blocked"
        private const val KEY_TIKTOK_COMMENTS_BLOCKED = "pref_tiktok_comments_blocked"
        private const val KEY_YOUTUBE_COMMENTS_BLOCKED = "pref_youtube_comments_blocked"
        private const val KEY_HIDE_SHORT_ENTRIES = "pref_hide_short_entries"
        private const val KEY_TOTAL_BLOCKED_COUNT = "pref_total_blocked_count"
        private const val KEY_LAST_BLOCKED_PLATFORM = "pref_last_blocked_platform"
        private const val KEY_LAST_BLOCKED_TIMESTAMP = "pref_last_blocked_timestamp"

        private const val KEY_PROTECTION_PAUSED = "pref_protection_paused"
        private const val KEY_USER_PROTECTION_ENABLED = "pref_user_protection_enabled"
        private const val KEY_THEME_MODE = "pref_theme_mode"
        const val THEME_LIGHT = "LIGHT"
        const val THEME_DARK = "DARK"
        const val THEME_SYSTEM = "SYSTEM"
        private const val KEY_BREAK_ENDS_AT = "pref_break_ends_at"
        private const val KEY_BREAK_STARTED_AT = "pref_break_started_at"
        private const val KEY_BREAK_DURATION_MINUTES = "pref_break_duration_minutes"
        private const val KEY_BREAK_DAILY_LIMIT = "pref_break_daily_limit"
        private const val KEY_BREAK_DAY_KEY = "pref_break_day_key"
        private const val KEY_BREAK_USED_TODAY = "pref_break_used_today"
        private const val KEY_BREAK_RESET_V3 = "pref_break_reset_v3"
        private const val KEY_BREAK_RESET_V4 = "pref_break_reset_v4"

        @Volatile
        private var INSTANCE: BlockPreferences? = null

        fun getInstance(context: Context): BlockPreferences {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BlockPreferences(context).also { INSTANCE = it }
            }
        }
    }
}
