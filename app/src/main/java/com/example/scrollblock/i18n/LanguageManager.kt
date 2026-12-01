package com.example.scrollblock.i18n

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

object LanguageManager {
    private const val PREFS_NAME = "scrollblock_language_prefs"
    private const val KEY_LANG = "selected_language"

    private val _currentLanguage = MutableStateFlow(AppLanguage.EN)
    val currentLanguage: StateFlow<AppLanguage> = _currentLanguage.asStateFlow()

    val LocalAppStrings = staticCompositionLocalOf<AppStrings> { TurkishStrings }

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANG, null)
        val initial = if (saved != null) {
            AppLanguage.fromCode(saved)
        } else {
            val systemLang = Locale.getDefault().language.lowercase()
            if (systemLang.startsWith("tr")) AppLanguage.TR else AppLanguage.EN
        }
        _currentLanguage.value = initial
        applyLocaleConfiguration(context, initial)
    }

    fun getCurrentLanguageSync(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANG, null)
        return if (saved != null) {
            AppLanguage.fromCode(saved)
        } else {
            val systemLang = Locale.getDefault().language.lowercase()
            if (systemLang.startsWith("tr")) AppLanguage.TR else AppLanguage.EN
        }
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        _currentLanguage.value = language
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANG, language.code).apply()

        applyLocaleConfiguration(context, language)

        // Ana ekran widget'larının dilini anında güncelle
        try {
            com.example.scrollblock.widget.ShortBanWidgetUpdater.updateAllWidgets(context.applicationContext)
        } catch (_: Exception) {
        }

        // Activity'yi anında yeniden başlat (recreate)
        findActivity(context)?.recreate()
    }

    private fun applyLocaleConfiguration(context: Context, language: AppLanguage) {
        try {
            val locale = if (language == AppLanguage.TR) Locale("tr", "TR") else Locale("en", "US")
            Locale.setDefault(locale)

            val res = context.resources
            val config = Configuration(res.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            @Suppress("DEPRECATION")
            res.updateConfiguration(config, res.displayMetrics)

            // Android 13+ (API 33+) Sistem Uygulama Dili (Per-App Language)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val localeManager = context.getSystemService(LocaleManager::class.java)
                localeManager?.applicationLocales = LocaleList(locale)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun findActivity(context: Context): Activity? {
        var ctx = context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }

    fun getStrings(language: AppLanguage): AppStrings {
        return when (language) {
            AppLanguage.TR -> TurkishStrings
            AppLanguage.EN -> EnglishStrings
        }
    }

    fun getStrings(): AppStrings = getStrings(_currentLanguage.value)
}
