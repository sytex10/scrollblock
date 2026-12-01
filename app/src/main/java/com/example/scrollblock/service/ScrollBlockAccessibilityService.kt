package com.example.scrollblock.service

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.example.scrollblock.detectors.instagram.InstaCommentsGuard
import com.example.scrollblock.detectors.instagram.InstaDmGuard
import com.example.scrollblock.detectors.instagram.InstaExploreGuard
import com.example.scrollblock.detectors.instagram.InstaHomeFeedGuard
import com.example.scrollblock.detectors.instagram.InstaReelsTabGuard
import com.example.scrollblock.detectors.tiktok.TikTokCommentsGuard
import com.example.scrollblock.detectors.tiktok.TikTokDmGuard
import com.example.scrollblock.detectors.tiktok.TikTokFeedGuard
import com.example.scrollblock.detectors.youtube.YoutubeCommentsGuard
import com.example.scrollblock.detectors.youtube.YoutubeShortsGuard
import com.example.scrollblock.overlay.ShortEntryOverlayManager
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.security.ParentalPinGuard
import com.example.scrollblock.security.PinManager
import com.example.scrollblock.updater.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ScrollBlock Erişilebilirlik Servisi (ShortBan UI Preview):
 *
 * Modüler Olay Dağıtıcısı (Router) ve Merkezi Geri Tuşu Kilidi:
 *  - Gelen her AccessibilityEvent'i bağımsız 11 modül dosyasına 0ms gecikmeyle yönlendirir.
 *  - Merkezi [lastGlobalBackTimestamp] (900ms) kilidi ile hiçbir modülün art arda
 *    çift GLOBAL_ACTION_BACK gönderip uygulamadan atmasına izin vermez.
 */
class ScrollBlockAccessibilityService : AccessibilityService() {

    private lateinit var preferences: BlockPreferences
    private lateinit var pinManager: PinManager
    private var overlayManager: ShortEntryOverlayManager? = null

    // Uygulama bazlı Merkezi Geri Tuşu Kilitleri:
    //  - TikTok: 900ms küresel kilit (çift geri ile uygulamadan atmayı önler)
    //  - Instagram: 250ms engelleyici türü bazlı kilit (Reels / Yorumlar birbirini bloklamaz)
    //  - Diğer (YouTube vb.): 900ms küresel kilit
    @Volatile
    private var currentEventPackage: String = ""
    @Volatile
    private var lastTrackedPackage: String = ""
    @Volatile
    private var wasProtectionPaused: Boolean = false
    @Volatile
    private var lastGlobalBackTimestamp: Long = 0L
    @Volatile
    private var lastTikTokBackTimestamp: Long = 0L
    private val lastInstagramBackByType = HashMap<String, Long>()
    private val logPrefix: String by lazy {
        if (applicationContext.packageName.endsWith(".adbtest")) "[ADBTEST] " else ""
    }

    // 11 Bağımsız Modül Guard
    private lateinit var parentalPinGuard: ParentalPinGuard
    private lateinit var instaHomeFeedGuard: InstaHomeFeedGuard
    private lateinit var instaReelsTabGuard: InstaReelsTabGuard
    private lateinit var instaExploreGuard: InstaExploreGuard
    private lateinit var instaDmGuard: InstaDmGuard
    private lateinit var instaCommentsGuard: InstaCommentsGuard
    private lateinit var youtubeShortsGuard: YoutubeShortsGuard
    private lateinit var youtubeCommentsGuard: YoutubeCommentsGuard
    private lateinit var tikTokFeedGuard: TikTokFeedGuard
    private lateinit var tikTokDmGuard: TikTokDmGuard
    private lateinit var tikTokCommentsGuard: TikTokCommentsGuard

    companion object {
        private const val TAG = "ScrollBlockRouter"
        const val GLOBAL_BACK_COOLDOWN_MS = 900L
        const val TIKTOK_BACK_COOLDOWN_MS = 900L
        const val TIKTOK_COMMENTS_COOLDOWN_MS = 450L
        const val INSTAGRAM_BACK_COOLDOWN_MS = 850L
        const val INSTAGRAM_COMMENTS_COOLDOWN_MS = 350L

        // Instagram'da yalnızca kullanıcının ekrana dokunup (TYPE_VIEW_CLICKED) açtığı
        // tam ekran Reels'leri yakalamak için son tıklama zamanı (kaydırmada ASLA tetiklenmez!)
        @Volatile
        var lastInstagramClickTime: Long = 0L

        private val NON_VIDEO_CLICK_IDS = arrayOf(
            "row_feed_button_like",
            "row_feed_button_comment",
            "row_feed_button_share",
            "row_feed_button_save",
            "like_button",
            "comment_button",
            "save_button",
            "feed_tab",
            "tab_feed",
            "search_tab",
            "tab_search",
            "profile_tab",
            "tab_profile"
        )

        private val TIKTOK_CREATION_ACTIVITY_KEYWORDS = arrayOf(
            "Record",
            "Publish",
            "MediaChoose",
            "Creation",
            "Draft",
            "Album",
            "Gallery",
            "VideoEdit",
            "CutSame",
            "MvChoose"
        )

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        var currentService: ScrollBlockAccessibilityService? = null
            private set

        fun clearOverlays() {
            currentService?.overlayManager?.clearAllOverlays()
        }
    }

    /**
     * Uygulama ve engelleyici türü bazlı güvenli GLOBAL_ACTION_BACK çalıştırıcısı:
     *  - TikTok (com.zhiliaoapp.musically vb.): 900ms küresel kilit (çift BACK çökmesini önler).
     *  - Instagram (com.instagram.android): 250ms tür bazlı kilit; farklı engelleyici türleri
     *    (ör. "Instagram Reels" ve "Instagram Yorum Kalkanı") birbirini ASLA kilitlemez.
     */
    fun performSafeGlobalBack(reason: String, platformToRecord: String? = null): Boolean {
        val now = SystemClock.uptimeMillis()
        val pkg = currentEventPackage
        val isTikTok = isTikTokPackage(pkg) ||
            (platformToRecord?.contains("TikTok", ignoreCase = true) == true)
        val isInstagram = !isTikTok && (
            isInstagramPackage(pkg) ||
                (platformToRecord?.contains("Instagram", ignoreCase = true) == true)
            )
        val instaCategory = platformToRecord ?: "Instagram"

        synchronized(this) {
            when {
                isTikTok -> {
                    val cooldown = if (platformToRecord?.contains("Yorum", ignoreCase = true) == true ||
                        platformToRecord?.contains("Comment", ignoreCase = true) == true
                    ) {
                        TIKTOK_COMMENTS_COOLDOWN_MS
                    } else {
                        TIKTOK_BACK_COOLDOWN_MS
                    }
                    val elapsed = now - lastTikTokBackTimestamp
                    if (lastTikTokBackTimestamp > 0L && elapsed < cooldown) {
                        Log.d(TAG, "TIKTOK GLOBAL_BACK BLOCKED by ${cooldown}ms lock (${elapsed}ms elapsed) [$reason]")
                        return false
                    }
                    lastTikTokBackTimestamp = now
                }
                isInstagram -> {
                    val cooldown = if (instaCategory.contains("Yorum", ignoreCase = true) ||
                        instaCategory.contains("Comment", ignoreCase = true)
                    ) {
                        INSTAGRAM_COMMENTS_COOLDOWN_MS
                    } else {
                        INSTAGRAM_BACK_COOLDOWN_MS
                    }
                    val lastTs = lastInstagramBackByType[instaCategory] ?: 0L
                    val elapsed = now - lastTs
                    if (lastTs > 0L && elapsed < cooldown) {
                        Log.d(TAG, "INSTA GLOBAL_BACK BLOCKED by ${cooldown}ms [$instaCategory] lock (${elapsed}ms elapsed) [$reason]")
                        return false
                    }
                    lastInstagramBackByType[instaCategory] = now
                }
                else -> {
                    val elapsed = now - lastGlobalBackTimestamp
                    if (lastGlobalBackTimestamp > 0L && elapsed < GLOBAL_BACK_COOLDOWN_MS) {
                        Log.d(TAG, "GLOBAL_BACK BLOCKED by 900ms lock (${elapsed}ms elapsed) [$reason]")
                        return false
                    }
                    lastGlobalBackTimestamp = now
                }
            }
        }

        val ok = performGlobalAction(GLOBAL_ACTION_BACK)
        if (ok) {
            if (platformToRecord != null) {
                preferences.recordBlock(platformToRecord)
            }
            val lockInfo = when {
                isTikTok -> "TikTok 900ms"
                isInstagram -> "Instagram 250ms/$instaCategory"
                else -> "Global 900ms"
            }
            Log.i(TAG, "${logPrefix}SAFE GLOBAL_BACK EXECUTED ($lockInfo) [$reason]")
        } else {
            synchronized(this) {
                when {
                    isTikTok -> lastTikTokBackTimestamp = 0L
                    isInstagram -> lastInstagramBackByType.remove(instaCategory)
                    else -> lastGlobalBackTimestamp = 0L
                }
            }
        }
        return ok
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        currentService = this
        _isServiceRunning.value = true
        currentEventPackage = ""
        lastTrackedPackage = ""
        wasProtectionPaused = false
        synchronized(this) {
            lastGlobalBackTimestamp = 0L
            lastTikTokBackTimestamp = 0L
            lastInstagramBackByType.clear()
        }
        lastInstagramClickTime = 0L
        UpdateManager.cleanupInstalledApks(applicationContext, forceAll = false)
        preferences = BlockPreferences.getInstance(applicationContext)
        pinManager = PinManager.getInstance(applicationContext)
        overlayManager = ShortEntryOverlayManager(this)
        ShortBanTileService.syncTile(applicationContext)

        // 11 Modülü Başlat
        parentalPinGuard = ParentalPinGuard(pinManager)
        instaHomeFeedGuard = InstaHomeFeedGuard(preferences)
        instaReelsTabGuard = InstaReelsTabGuard(preferences)
        instaExploreGuard = InstaExploreGuard(preferences)
        instaDmGuard = InstaDmGuard(preferences)
        instaCommentsGuard = InstaCommentsGuard(preferences)
        youtubeShortsGuard = YoutubeShortsGuard(preferences)
        youtubeCommentsGuard = YoutubeCommentsGuard(preferences)
        tikTokFeedGuard = TikTokFeedGuard(preferences)
        tikTokDmGuard = TikTokDmGuard(preferences)
        tikTokCommentsGuard = TikTokCommentsGuard(preferences)

        Log.i(TAG, "${logPrefix}ScrollBlock Accessibility Service Router connected (pkg=${applicationContext.packageName}).")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == applicationContext.packageName) return

        // Aktif paket değiştiğinde önceki pakete ait guard durumlarını (isDmSessionLocked,
        // inExploreContext, bekleyen Runnable'lar vb.) anında sıfırla!
        if (lastTrackedPackage.isNotEmpty() && lastTrackedPackage != packageName) {
            resetGuardsForPackage(lastTrackedPackage, nextPackage = packageName)
        }
        lastTrackedPackage = packageName
        currentEventPackage = packageName

        val rootNode = rootInActiveWindow ?: return

        // 1. PIN Koruması ve Dış Müdahale Engeli (Yalnızca ShortBan Özel Sayfaları)
        if (parentalPinGuard.handle(this, packageName, event, rootNode)) {
            return
        }

        // Genel engelleme anahtarı kapalıysa (veya Mola aktifse) yalnızca geçiş anında temizlik yap
        if (!preferences.isProtectionActiveSync()) {
            if (!wasProtectionPaused) {
                wasProtectionPaused = true
                overlayManager?.clearAllOverlays()
                resetAllGuards()
            }
            return
        }
        wasProtectionPaused = false

        // İlgili olay tiplerini filtrele (Sıfır gecikmeli geçiş)
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED &&
            eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED &&
            eventType != AccessibilityEvent.TYPE_VIEW_CLICKED
        ) return

        try {
            // 2. Instagram Olay Dağıtımı
            if (isInstagramPackage(packageName)) {
                // 0. milisaniye ön-kilitleme: DM ekranındayken videoya ilk tıklamada
                // tam ekran oynatıcı açılmadan ÖNCE yapışkan DM kilidini anında devreye al!
                if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
                    if (instaDmGuard.isDmModeActive(this, rootNode)) {
                        instaDmGuard.activateStickyDmLock()
                    }
                    // Yalnızca kullanıcı tıklamalarını (TYPE_VIEW_CLICKED) kaydet (kaydırmada ASLA güncellenmez!)
                    val srcId = event.source?.viewIdResourceName?.lowercase() ?: ""
                    val isNonVideoUiClick = srcId.isNotEmpty() && NON_VIDEO_CLICK_IDS.any { srcId.contains(it) }
                    if (!isNonVideoUiClick) {
                        lastInstagramClickTime = SystemClock.uptimeMillis()
                    }
                }

                // Öncelik Sırası: Yorumlar -> DM -> Reels Sekmesi -> Keşfet / Ana Sayfa
                if (instaCommentsGuard.handle(this, rootNode, event)) return
                if (instaDmGuard.handle(this, rootNode, event)) return
                if (instaReelsTabGuard.handle(this, rootNode, event)) return

                val isDmActive = InstaDmGuard.isDmSessionLocked || instaDmGuard.isDmModeActive(this, rootNode)
                if (!isDmActive) {
                    if (instaExploreGuard.handle(this, rootNode, event, isFromDm = false)) return
                    if (instaHomeFeedGuard.handle(this, rootNode, event, isFromDm = false)) return
                }
                return
            }

            // 3. YouTube Olay Dağıtımı
            if (isYouTubePackage(packageName)) {
                if (youtubeCommentsGuard.handle(this, rootNode, event)) return
                if (youtubeShortsGuard.handle(this, rootNode, event)) return
                return
            }

            // 4. TikTok Olay Dağıtımı
            if (isTikTokPackage(packageName)) {
                // Alt bardaki Ana Sayfa / Gelen Kutusu / Profil sekmelerine tıklanırsa + yükleme iznini sıfırla
                if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
                    TikTokFeedGuard.isBottomNavTabClick(this, rootNode, event)
                ) {
                    TikTokFeedGuard.creationGraceUntil = 0L
                }

                // 1) + (Oluştur / Create) butonu tıklaması (etiket veya alt orta koordinat) -> 5 dk yükleme izni
                if (eventType == AccessibilityEvent.TYPE_VIEW_CLICKED &&
                    TikTokFeedGuard.isCreationOrUploadClick(this, rootNode, event)
                ) {
                    TikTokFeedGuard.activateCreationGrace()
                    return
                }

                // 2) Kamera / Galeri / Düzenleme / Paylaşım Activity pencere açılışı -> 5 dk yükleme izni
                if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                    val clsName = event.className?.toString() ?: ""
                    if (clsName.isNotEmpty() &&
                        TIKTOK_CREATION_ACTIVITY_KEYWORDS.any { clsName.contains(it, ignoreCase = true) }
                    ) {
                        TikTokFeedGuard.activateCreationGrace()
                        return
                    }
                }

                // 3) Yükleme izni aktif olduğu sürece TikTok kalkanlarını tamamen sessiz tut
                if (SystemClock.uptimeMillis() < TikTokFeedGuard.creationGraceUntil) {
                    return
                }

                // Video yükleme / galeri / düzenleme / kapak seçimi / paylaşım ekranlarında tüm TikTok kalkanlarını pasif tut
                if (TikTokDmGuard.isTikTokCreationOrUploadScreen(rootNode)) return

                // Öncelik Sırası: Yorumlar -> DM -> Ana Akış
                if (tikTokCommentsGuard.handle(this, rootNode, event)) return

                // TikTok'ta DM oturum kilidi aktifse TikTokFeedGuard kesinlikle pasif bırakılır
                if (tikTokDmGuard.handle(this, rootNode, event)) return
                if (TikTokDmGuard.isDmSessionLocked || tikTokDmGuard.isDmModeActive(this, rootNode)) return

                if (tikTokFeedGuard.handle(this, rootNode, event, isFromDm = false)) return
                return
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in modular event dispatching", e)
        }
    }

    private fun resetGuardsForPackage(previousPackage: String, nextPackage: String) {
        when {
            isInstagramPackage(previousPackage) && !isInstagramPackage(nextPackage) -> {
                instaHomeFeedGuard.reset()
                instaReelsTabGuard.reset()
                instaExploreGuard.reset()
                instaDmGuard.reset()
                instaCommentsGuard.reset()
                lastInstagramClickTime = 0L
                synchronized(this) { lastInstagramBackByType.clear() }
                Log.d(TAG, "${logPrefix}Instagram guard durumları sıfırlandı ($previousPackage -> $nextPackage).")
            }
            isTikTokPackage(previousPackage) && !isTikTokPackage(nextPackage) -> {
                val clearCreationGrace = !isSystemSettingsPackage(nextPackage)
                tikTokFeedGuard.reset(clearCreationGrace = clearCreationGrace)
                tikTokDmGuard.reset()
                tikTokCommentsGuard.reset()
                Log.d(TAG, "${logPrefix}TikTok guard durumları sıfırlandı ($previousPackage -> $nextPackage).")
            }
            isYouTubePackage(previousPackage) && !isYouTubePackage(nextPackage) -> {
                youtubeShortsGuard.reset()
                youtubeCommentsGuard.reset()
                Log.d(TAG, "${logPrefix}YouTube guard durumları sıfırlandı ($previousPackage -> $nextPackage).")
            }
            isSystemSettingsPackage(previousPackage) && !isSystemSettingsPackage(nextPackage) -> {
                parentalPinGuard.reset()
            }
        }
    }

    private fun resetAllGuards() {
        if (!::instaHomeFeedGuard.isInitialized) return
        instaHomeFeedGuard.reset()
        instaReelsTabGuard.reset()
        instaExploreGuard.reset()
        instaDmGuard.reset()
        instaCommentsGuard.reset()
        youtubeShortsGuard.reset()
        youtubeCommentsGuard.reset()
        tikTokFeedGuard.reset()
        tikTokDmGuard.reset()
        tikTokCommentsGuard.reset()
        parentalPinGuard.reset()
        lastInstagramClickTime = 0L
        synchronized(this) {
            lastInstagramBackByType.clear()
        }
    }

    private fun isSystemSettingsPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p == "com.android.settings" ||
            p == "com.miui.securitycenter" ||
            p == "com.google.android.packageinstaller" ||
            p == "com.android.packageinstaller" ||
            p == "com.samsung.android.lool"
    }

    private fun isInstagramPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p == "com.instagram.android" || p == "com.instagram.lite"
    }

    private fun isYouTubePackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        if (p.contains("music") || p.contains("creator") || p.contains("studio") ||
            p.contains("kids") || p.contains("tv") || p.contains("unplugged")
        ) {
            return false
        }
        return p == "com.google.android.youtube" ||
                p == "app.revanced.android.youtube" ||
                p == "com.vanced.android.youtube"
    }

    private fun isTikTokPackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return p == "com.zhiliaoapp.musically" ||
                p == "com.ss.android.ugc.trill" ||
                p == "com.ss.android.ugc.aweme" ||
                p == "com.zhiliaoapp.musically.go" ||
                p == "com.ss.android.ugc.trill.go"
    }

    override fun onInterrupt() {
        overlayManager?.clearAllOverlays()
        resetAllGuards()
        Log.w(TAG, "${logPrefix}ScrollBlock Accessibility Service Router interrupted")
    }

    override fun onDestroy() {
        overlayManager?.clearAllOverlays()
        resetAllGuards()
        currentEventPackage = ""
        lastTrackedPackage = ""
        wasProtectionPaused = false
        synchronized(this) {
            lastGlobalBackTimestamp = 0L
            lastTikTokBackTimestamp = 0L
            lastInstagramBackByType.clear()
        }

        super.onDestroy()
        if (currentService == this) {
            currentService = null
        }
        _isServiceRunning.value = false
        ShortBanTileService.syncTile(applicationContext)
        Log.i(TAG, "${logPrefix}ScrollBlock Accessibility Service Router destroyed")
    }
}
