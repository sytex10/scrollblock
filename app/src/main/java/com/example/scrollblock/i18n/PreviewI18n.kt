package com.example.scrollblock.i18n

/**
 * Anlık dil geçişi yardımcıları.
 *  - tl(tr, en): Metnin iki dildeki halini doğrudan alır.
 *  - t(tr): Türkçe kaynak metni PreviewTranslations sözlüğünden İngilizceye çevirir.
 * MainActivity, dil değiştiğinde tüm ağacı key(currentLang) ile yeniden oluşturur;
 * böylece tüm ekranlar ANINDA seçilen dile geçer.
 */
fun isEnglishUi(): Boolean = LanguageManager.currentLanguage.value == AppLanguage.EN

fun tl(tr: String, en: String): String = if (isEnglishUi()) en else tr

fun t(tr: String): String = if (isEnglishUi()) (PreviewTranslations.lookup(tr) ?: tr) else tr
