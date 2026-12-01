package com.example.scrollblock.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import com.example.scrollblock.MainActivity
import com.example.scrollblock.R
import com.example.scrollblock.i18n.AppLanguage
import com.example.scrollblock.i18n.LanguageManager
import com.example.scrollblock.preferences.BlockPreferences

object ShortBanWidgetUpdater {

    private const val COLOR_NUM_LIGHT = 0xFF0F172A.toInt()
    private const val COLOR_NUM_DARK = 0xFFF8FAFC.toInt()

    private const val COLOR_ACCENT_LIGHT = 0xFF059669.toInt()
    private const val COLOR_ACCENT_DARK = 0xFF10B981.toInt()

    private const val COLOR_LABEL_LIGHT = 0xFF64748B.toInt()
    private const val COLOR_LABEL_DARK = 0xFF94A3B8.toInt()

    private const val COLOR_DIVIDER_LIGHT = 0xFFE2E8F0.toInt()
    private const val COLOR_DIVIDER_DARK = 0xFF1E3A31.toInt()

    private fun isDarkThemeActive(context: Context, prefs: BlockPreferences): Boolean {
        return when (prefs.getThemeModeSync()) {
            BlockPreferences.THEME_DARK -> true
            BlockPreferences.THEME_LIGHT -> false
            else -> {
                val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun updateAllWidgets(context: Context) {
        val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
        val prefs = BlockPreferences.getInstance(context)
        val blockedCount = prefs.getTotalBlockedCountSync()

        val isDark = isDarkThemeActive(context, prefs)
        val isEnglish = LanguageManager.getCurrentLanguageSync(context) == AppLanguage.EN

        val timeSavedFormatted = prefs.formatSavedTime(blockedCount, isEnglish)

        // Dinamik Tema Renkleri
        val bgRes = if (isDark) R.drawable.bg_widget_card_dark else R.drawable.bg_widget_card
        val numColor = if (isDark) COLOR_NUM_DARK else COLOR_NUM_LIGHT
        val accentColor = if (isDark) COLOR_ACCENT_DARK else COLOR_ACCENT_LIGHT
        val labelColor = if (isDark) COLOR_LABEL_DARK else COLOR_LABEL_LIGHT
        val dividerColor = if (isDark) COLOR_DIVIDER_DARK else COLOR_DIVIDER_LIGHT

        // Dinamik Dil Etiketleri
        val blockedBadgeText = if (isEnglish) "BLOCKED" else "ENGELLENEN"
        val blockedLabelText = if (isEnglish) "Blocked Videos" else "Engellenen Video"
        val timeBadgeText = if (isEnglish) "TIME SAVED" else "SÜRE KAZANCI"
        val timeLabelText = if (isEnglish) "Time Saved" else "Kazanılan Süre"

        // PendingIntent to launch ShortBan MainActivity
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 1. Update BlockedCountWidgetProvider (Widget 1)
        val blockedCountComponent = ComponentName(context, BlockedCountWidgetProvider::class.java)
        val blockedIds = appWidgetManager.getAppWidgetIds(blockedCountComponent)
        if (blockedIds != null && blockedIds.isNotEmpty()) {
            for (appWidgetId in blockedIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_blocked_count)
                views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
                views.setTextColor(R.id.widget_badge_text, accentColor)
                views.setTextViewText(R.id.widget_blocked_count_text, "$blockedCount")
                views.setTextColor(R.id.widget_blocked_count_text, numColor)
                views.setTextViewText(R.id.widget_label, blockedLabelText)
                views.setTextColor(R.id.widget_label, labelColor)
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        // 2. Update TimeSavedWidgetProvider (Widget 2)
        val timeSavedComponent = ComponentName(context, TimeSavedWidgetProvider::class.java)
        val timeIds = appWidgetManager.getAppWidgetIds(timeSavedComponent)
        if (timeIds != null && timeIds.isNotEmpty()) {
            for (appWidgetId in timeIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_time_saved)
                views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)
                views.setTextViewText(R.id.widget_badge_text, timeBadgeText)
                views.setTextColor(R.id.widget_badge_text, accentColor)
                views.setTextViewText(R.id.widget_time_saved_text, timeSavedFormatted)
                views.setTextColor(R.id.widget_time_saved_text, numColor)
                views.setTextViewText(R.id.widget_label, timeLabelText)
                views.setTextColor(R.id.widget_label, labelColor)
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        // 3. Update SummaryWidgetProvider (Widget 3)
        val summaryComponent = ComponentName(context, SummaryWidgetProvider::class.java)
        val summaryIds = appWidgetManager.getAppWidgetIds(summaryComponent)
        if (summaryIds != null && summaryIds.isNotEmpty()) {
            for (appWidgetId in summaryIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_summary)
                views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

                views.setTextViewText(R.id.widget_summary_left_badge, blockedBadgeText)
                views.setTextColor(R.id.widget_summary_left_badge, accentColor)
                views.setTextViewText(R.id.widget_summary_blocked_count, "$blockedCount")
                views.setTextColor(R.id.widget_summary_blocked_count, numColor)
                views.setTextViewText(R.id.widget_summary_left_label, blockedLabelText)
                views.setTextColor(R.id.widget_summary_left_label, labelColor)

                views.setInt(R.id.widget_summary_divider, "setBackgroundColor", dividerColor)

                views.setTextViewText(R.id.widget_summary_right_badge, timeBadgeText)
                views.setTextColor(R.id.widget_summary_right_badge, accentColor)
                views.setTextViewText(R.id.widget_summary_time_saved, timeSavedFormatted)
                views.setTextColor(R.id.widget_summary_time_saved, numColor)
                views.setTextViewText(R.id.widget_summary_right_label, timeLabelText)
                views.setTextColor(R.id.widget_summary_right_label, labelColor)

                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
