package com.example.scrollblock.detectors.instagram

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService
import kotlin.math.abs

/**
 * 4. InstaDmGuard (Proaktif DM Oturum Kilidi + 1. Tıklamada Kesin Tek Video İzni):
 *  - Kullanıcı DM sohbet listesine veya herhangi bir DM sohbetine girdiği ANDA
 *    [isDmSessionLocked] = true olarak önceden aktif edilir.
 *  - Böylece kullanıcı sohbetteki videoya 1. kez tıkladığında gard zaten DM modundadır;
 *    InstaHomeFeedGuard kesinlikle devreye girmez ve 1. tıklamada izin doğrudan çalışır.
 *  - BlockPreferences.isInstagramDmReelsAllowedSync() ("pref_instagram_dm_reels_allowed", varsayılan: false):
 *      * Ayar KAPALI (false) ise: 1. videoya bile izin vermez; 0ms'de 1 kez GLOBAL_ACTION_BACK atar.
 *      * Ayar AÇIK (true) ise: 1. videoya kesintisiz izin verir; TYPE_WINDOW_CONTENT_CHANGED olaylarında
 *        asla geri atmaz. Yalnızca kullanıcı dikey kaydırdığında (TYPE_VIEW_SCROLLED) 1 kez
 *        GLOBAL_ACTION_BACK ile sohbete döndürür ve [isDmSessionLocked] = true tutar.
 */
class InstaDmGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "InstaDmGuard"
        private const val PKG = "com.instagram.android:id/"
        private const val GRACE_MS = 180L
        private const val DM_TRANSITION_WINDOW_MS = 2500L
        private const val DM_STICKY_LOCK_MS = 15_000L
        private const val DM_VIDEO_CLICK_GRACE_MS = 2500L
        private const val POST_BACK_LOCK_GRACE_MS = 1200L

        private val AUTHOR_IDENTITY_IDS = arrayOf(
            "clips_author_username",
            "clips_author_info_component",
            "row_feed_photo_profile_name",
            "user_name",
            "username",
            "clips_author_profile_pic"
        )

        private val GENERIC_OVERLAY_WORDS = setOf(
            "beğen", "like", "yorum", "yorum yap", "yorumlar", "comment", "comments",
            "paylaş", "share", "gönder", "send", "daha fazla", "more", "devamı",
            "takip et", "follow", "takip ediliyor", "following", "orijinal ses", "original audio",
            "ses", "audio", "reels", "reel", "mesaj gönder", "mesaj yaz", "send a message",
            "message...", "hızlı yanıt", "quick reply", "geri", "back", "kamera", "camera",
            "sesi aç", "sesi kapat", "mute", "unmute", "oynat", "duraklat", "play", "pause",
            "tam ekran", "full screen", "fullscreen"
        )

        private val DM_CHAT_HEADER_IDS = arrayOf(
            "direct_thread_header",
            "direct_thread_fragment",
            "header_call_button",
            "header_video_call_button",
            "row_thread_message",
            "direct_text_message",
            "message_list"
        )

        private val DM_COMPOSER_IDS = arrayOf(
            "message_composer",
            "reply_composer",
            "direct_reply",
            "direct_reply_composer",
            "clips_direct_reply_composer",
            "direct_thread_composer",
            "row_thread_composer",
            "row_thread_composer_edittext"
        )

        private val DM_REPLY_BAR_PHRASES = arrayOf(
            "mesaj gönder",
            "mesaj yaz",
            "send a message",
            "message...",
            "hızlı yanıt",
            "quick reply",
            "yanıt gönder",
            "send reply"
        )

        private val DM_INBOX_NATIVE_IDS = arrayOf(
            "direct_inbox",
            "inbox_recycler_view",
            "row_inbox_container",
            "direct_inbox_search",
            "direct_inbox_notes_tray"
        )

        private val NON_DM_MAIN_TABS = arrayOf(
            "feed_tab", "tab_feed",
            "search_tab", "tab_search",
            "clips_tab", "tab_clips",
            "profile_tab", "tab_profile"
        )

        private val NON_DM_TAB_LABELS = setOf(
            "ana sayfa", "home", "başlangıç",
            "ara", "search", "ara ve keşfet", "search and explore", "keşfet", "explore",
            "reels", "reel", "profil", "profile"
        )

        private val DM_ENTRY_LABELS = setOf(
            "mesajlar", "messages", "direct", "sohbetler", "chats", "mesaj gönder"
        )

        @Volatile
        var isDmSessionLocked: Boolean = false
            internal set

        /**
         * DM'den açılan tam ekran videonun altındaki kesin ayırt edici hızlı yanıt/mesaj çubuğu tespiti:
         *  - View ID: message_composer, reply_composer, direct_reply, direct_thread_composer vb.
         *  - Alt şeritte (%75..%100) text / contentDescription / hintText:
         *    "Mesaj gönder...", "Send a message...", "Hızlı yanıt" vb.
         * Ana Sayfa veya Keşfet'ten açılan Reels'lerde bu kutu ASLA bulunmaz.
         */
        internal fun hasDmVideoReplyBar(rootNode: AccessibilityNodeInfo): Boolean {
            if (hasAnyVisibleNativeIdStatic(rootNode, DM_COMPOSER_IDS)) {
                return true
            }
            if (InstagramCommon.hasDmQuickReplyBar(rootNode)) {
                return true
            }
            val h = NodeUtils.windowHeight(rootNode)
            if (h <= 0) return false
            val rect = Rect()
            return NodeUtils.anyNodeMatches(rootNode) { node ->
                if (!node.isVisibleToUser) return@anyNodeMatches false
                val vid = node.viewIdResourceName?.lowercase() ?: ""
                if (vid.contains("reply_composer") ||
                    vid.contains("direct_reply") ||
                    vid.contains("message_composer") ||
                    vid.contains("quick_reply")
                ) {
                    node.getBoundsInScreen(rect)
                    if (rect.width() > 0 && rect.height() > 0) return@anyNodeMatches true
                }
                node.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0 || rect.exactCenterY() < h * 0.75f) {
                    return@anyNodeMatches false
                }
                val text = node.text?.toString()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.toString()?.lowercase() ?: ""
                } else {
                    ""
                }
                val combined = "$text $desc $hint"
                DM_REPLY_BAR_PHRASES.any { combined.contains(it) }
            }
        }

        private fun hasAnyVisibleNativeIdStatic(root: AccessibilityNodeInfo, ids: Array<String>): Boolean {
            val rect = Rect()
            for (id in ids) {
                val nodes = try {
                    root.findAccessibilityNodeInfosByViewId(PKG + id)
                } catch (_: Exception) {
                    null
                } ?: continue
                for (n in nodes) {
                    if (!n.isVisibleToUser) continue
                    n.getBoundsInScreen(rect)
                    if (rect.width() > 0 && rect.height() > 0) {
                        return true
                    }
                }
            }
            return false
        }
    }

    private var isFirstDmVideoOpen: Boolean = false
    private var firstVideoOpenedAt: Long = 0L
    private var initialVideoIdentity: String? = null
    private var initialScrollIndex: Int = -1
    private var lastDmScreenTimestamp: Long = 0L
    private var dmStickyLockUntil: Long = 0L
    private var lastDmVideoClickTime: Long = 0L
    private var lastDmBackTimestamp: Long = 0L

    fun activateStickyDmLock() {
        val now = SystemClock.uptimeMillis()
        if (preferences.isInstagramDmReelsAllowedSync()) {
            isDmSessionLocked = true
            lastDmScreenTimestamp = now
            lastDmVideoClickTime = now
            dmStickyLockUntil = now + DM_STICKY_LOCK_MS
        }
    }

    private fun activateStickyDmLock(now: Long) {
        isDmSessionLocked = true
        lastDmScreenTimestamp = now
        if (preferences.isInstagramDmReelsAllowedSync()) {
            dmStickyLockUntil = now + DM_STICKY_LOCK_MS
        } else {
            dmStickyLockUntil = maxOf(dmStickyLockUntil, now + DM_TRANSITION_WINDOW_MS)
        }
    }

    private fun isStickyDmLockActive(now: Long): Boolean {
        return isDmSessionLocked || (dmStickyLockUntil > 0L && now < dmStickyLockUntil)
    }

    fun isDmModeActive(service: AccessibilityService, rootNode: AccessibilityNodeInfo): Boolean {
        val now = SystemClock.uptimeMillis()

        // Tam ekran video oynatıcı açıkken DM kilidini ASLA sıfırlama!
        val fullscreenVideoOpen = isFirstDmVideoOpen ||
            InstagramCommon.hasClipsViewerViewPagerNative(rootNode, 0, 0)
        if (fullscreenVideoOpen && isStickyDmLockActive(now)) {
            isDmSessionLocked = true
            if (preferences.isInstagramDmReelsAllowedSync()) {
                dmStickyLockUntil = now + DM_STICKY_LOCK_MS
            }
            return true
        }

        // DM sohbet başlığı / mesaj kutusu / gelen kutusu aktifse %100 DM ekranındayız
        if (isStrictDmChatHeaderOrInbox(rootNode) || hasBottomMessageComposer(rootNode)) {
            activateStickyDmLock(now)
            return true
        }

        // DM içinden videoya yeni tıklandıysa (geçiş animasyonu) veya altta DM yanıt kutusu varsa DM aktif
        val inVideoClickTransition = lastDmVideoClickTime > 0L && (now - lastDmVideoClickTime < DM_VIDEO_CLICK_GRACE_MS)
        if (inVideoClickTransition || hasDmVideoReplyBar(rootNode)) {
            activateStickyDmLock(now)
            return true
        }

        // Yalnızca tam ekran oynatıcı KAPALIYKEN ve kullanıcı kesin olarak DM dışındaki bir ana sekmeye
        // (feed_tab, search_tab, clips_tab, profile_tab) geçtiyse DM kilidini sıfırla!
        if (!fullscreenVideoOpen &&
            isNonDmBottomBarSelected(service, rootNode) &&
            now - lastDmBackTimestamp >= POST_BACK_LOCK_GRACE_MS
        ) {
            isDmSessionLocked = false
            lastDmScreenTimestamp = 0L
            dmStickyLockUntil = 0L
            lastDmVideoClickTime = 0L
            resetSession()
            return false
        }

        if (isStickyDmLockActive(now)) {
            isDmSessionLocked = true
            return true
        }

        return false
    }

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        if (!preferences.isInstagramEnabledSync()) {
            reset()
            return false
        }

        val now = SystemClock.uptimeMillis()

        // =========================================================================
        // 0ms ULTRA-HIZLI DM 2. VİDEO KAYDIRMA YAKALAYICI (SIFIR BFS / ANINDA TEPKİ):
        // DM 1. videosu açıkken (isFirstDmVideoOpen == true) ve 180ms açılış animasyonu
        // geçtikten hemen sonra TYPE_VIEW_SCROLLED geldiği 0. milisaniyede — yeni videonun
        // yüklenmesini veya ağaç taramasını BEKLEMEDEN — 1 kez GLOBAL_ACTION_BACK ile sohbete dön!
        // =========================================================================
        if (isFirstDmVideoOpen && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            // Kullanıcı kendi geri tuşuna basıp DM sohbetine döndüyse sohbet kaydırmasını engelleme (<0.3ms IPC)
            if (hasAnyVisibleNativeId(rootNode, DM_CHAT_HEADER_IDS)) {
                isDmSessionLocked = true
                lastDmScreenTimestamp = now
                resetSession()
                return true
            }

            if (now - firstVideoOpenedAt <= GRACE_MS) {
                if (initialScrollIndex < 0 && event.fromIndex >= 0) {
                    initialScrollIndex = event.fromIndex
                }
                return true
            }

            if (isDmSwipeScrollEvent(event)) {
                lastDmBackTimestamp = now
                lastDmScreenTimestamp = now
                performCentralBack(service, "InstaDmGuard: DM 2. videoya kaydırma 0ms yakalandı -> sohbete dön")
                resetSession() // isFirstDmVideoOpen = false; isDmSessionLocked TRUE kalır!
                return true
            }
            return true
        }

        // DM gelen kutusundan YATAY kaydırma (swipe) ile ana akışa/Reels'e çıkılıyorsa kilidi düşür;
        // ANCAK 1. DM videosu oynatılırken (isFirstDmVideoOpen == true) veya videoya yeni tıklandıysa
        // ya da tam ekran oynatıcı açıkken küçük yatay dokunuşlarda DM kilidini ASLA düşürme!
        val inVideoClickTransition = lastDmVideoClickTime > 0L && (now - lastDmVideoClickTime < DM_VIDEO_CLICK_GRACE_MS)
        if (!isFirstDmVideoOpen &&
            !inVideoClickTransition &&
            !InstagramCommon.hasClipsViewerViewPagerNative(rootNode, 0, 0) &&
            event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
            isHorizontalSwipeEvent(event)
        ) {
            isDmSessionLocked = false
            dmStickyLockUntil = 0L
            lastDmScreenTimestamp = 0L
            lastDmVideoClickTime = 0L
            resetSession()
            Log.i(TAG, "Instagram DM oturum kilidi düşürüldü (DM dışına yatay kaydırma algılandı).")
            return false
        }

        // 0. Tıklama olaylarında DM girişi / çıkışı ve DM içi video tıklamasını anında yakala (15sn yapışkan kilit)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            when (detectClickedTabOrDmEntry(service, rootNode, event)) {
                ClickIntent.ENTER_DM -> {
                    activateStickyDmLock(now)
                    resetSession()
                    Log.i(TAG, "AŞAMA 1: Instagram DM yapışkan oturum kilidi ÖNCEDEN AKTİF (DM girişine tıklandı).")
                }
                ClickIntent.LEAVE_DM -> {
                    isDmSessionLocked = false
                    lastDmScreenTimestamp = 0L
                    dmStickyLockUntil = 0L
                    lastDmVideoClickTime = 0L
                    resetSession()
                    Log.i(TAG, "Instagram DM oturum kilidi kaldırıldı (Ana sekme tıklandı).")
                    return false
                }
                ClickIntent.NONE -> {
                    // DM sohbetinde başka bir mesaja/videoya tıklandığında önceki video oturumunu temizle
                    // ve yeni 15 saniyelik yapışkan DM kilidini tazele (2. ayrı DM videosu da sorunsuz açılsın!)
                    val onDmChatUi = isStrictDmChatHeaderOrInbox(rootNode) || hasBottomMessageComposer(rootNode)
                    if (onDmChatUi) {
                        resetSession()
                        lastDmVideoClickTime = now
                        activateStickyDmLock(now)
                    } else if (isStickyDmLockActive(now)) {
                        lastDmVideoClickTime = now
                        activateStickyDmLock(now)
                    }
                }
            }
        }

        // AŞAMA 1.1: ÖNCE Tam ekran Reels / video oynatıcı açık mı kontrol et!
        // Videoya 1. tıklamada sohbet başlığı arkada kısa süre görünse bile asla resetSession() çağırma.
        val isClipsOpen = InstagramCommon.hasFullscreenReelsPlayer(
            service, rootNode, event, allowLithoOnScroll = true
        )
        if (isClipsOpen) {
            val hasReplyBar = hasDmVideoReplyBar(rootNode)
            val recentlyInDm = lastDmScreenTimestamp > 0L && (now - lastDmScreenTimestamp <= DM_TRANSITION_WINDOW_MS)
            val openedFromDm = hasReplyBar || recentlyInDm || isStickyDmLockActive(now)
            if (!openedFromDm) {
                return false // DM'den açılmadı -> Keşfet / Ana Sayfa 0ms engellemesi çalışsın
            }

            // DM'den açılan video -> Tam ekran oynatıcı açıkken kilidi ASLA sıfırlama, yapışkan kilidi yenile!
            activateStickyDmLock(now)

            // KESİN KURAL: UI ile birebir aynı BlockPreferences getter'ını oku ("pref_instagram_dm_reels_allowed")
            val allowFirstVideo = preferences.isInstagramDmReelsAllowedSync()

            // DURUM 1: Ayar KAPALI (false) -> 1. videoya bile izin verme, 0ms'de 1x BACK at ve sohbete dön!
            if (!allowFirstVideo) {
                resetSession()
                lastDmBackTimestamp = now
                lastDmScreenTimestamp = now
                performCentralBack(service, "InstaDmGuard: DM izni KAPALI (0ms geri -> sohbete dön)")
                return true
            }

            // DURUM 2: Ayar AÇIK (true) -> 1. videoya KESİNLİKLE İZİN VER (return true -> Home/Explore çalışmaz!)
            val currentIdentity = extractStableDmVideoIdentity(rootNode)
            if (!isFirstDmVideoOpen) {
                isFirstDmVideoOpen = true
                firstVideoOpenedAt = now
                initialVideoIdentity = currentIdentity
                initialScrollIndex = if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && event.fromIndex >= 0) {
                    event.fromIndex
                } else {
                    -1
                }
                Log.i(TAG, "AŞAMA 1: Instagram DM 1. Video İzni AKTİF (identity=$initialVideoIdentity)")
                return true
            }

            // İlk 180ms açılış animasyonu koruması: 1. video yeni render olduysa kimliğini sabitle
            if (now - firstVideoOpenedAt <= GRACE_MS) {
                if (initialVideoIdentity.isNullOrEmpty() && !currentIdentity.isNullOrEmpty()) {
                    initialVideoIdentity = currentIdentity
                    Log.d(TAG, "DM 1. video kimliği sabitlendi: $initialVideoIdentity")
                }
                if (initialScrollIndex < 0 && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && event.fromIndex >= 0) {
                    initialScrollIndex = event.fromIndex
                }
                return true
            }

            // 180ms SONRASI: Aşağı/yukarı kaydırma (TYPE_VIEW_SCROLLED) VEYA 2. videoya geçiş (yazar/içerik değişimi)
            val isSwipeScroll = isDmSwipeScrollEvent(event)
            val identityChanged = !initialVideoIdentity.isNullOrEmpty() &&
                !currentIdentity.isNullOrEmpty() &&
                currentIdentity != initialVideoIdentity

            if (isSwipeScroll || identityChanged) {
                val triggerReason = if (isSwipeScroll) {
                    "InstaDmGuard: DM videosunda kaydırma algılandı -> sohbete dön"
                } else {
                    "InstaDmGuard: DM 2. videoya geçildi ($initialVideoIdentity -> $currentIdentity) -> sohbete dön"
                }
                lastDmBackTimestamp = now
                lastDmScreenTimestamp = now
                performCentralBack(service, triggerReason)
                resetSession() // isFirstDmVideoOpen sıfırlanır; isDmSessionLocked TRUE kalır!
                return true
            }

            // 1. video kimliği ilk 400ms'de henüz boş kaldıysa ilk sabitlenen kimliği kaydet
            if (initialVideoIdentity.isNullOrEmpty() && !currentIdentity.isNullOrEmpty()) {
                initialVideoIdentity = currentIdentity
            }

            return true // 1. video kesintisiz izlenmeye devam ediyor
        }

        // AŞAMA 1.2: Tam ekran video KAPALIYKEN kesin DM sohbet başlığı / mesaj balonu / gelen kutusu ekranı -> %100 DM ekranı!
        // Olayı tüket (return true) ki InstaHomeFeedGuard / InstaExploreGuard ASLA çalışmasın!
        if (isStrictDmChatHeaderOrInbox(rootNode)) {
            activateStickyDmLock(now)
            resetSession()
            return true
        }

        // AŞAMA 1.3: Tam ekran video KAPALIYKEN: Mesaj yazma kutusu (message_composer / "Mesaj gönder...") -> %100 DM ekranı!
        if (hasBottomMessageComposer(rootNode)) {
            activateStickyDmLock(now)
            resetSession()
            return true
        }

        // DM içinden videoya tıklandıktan hemen sonraki geçiş animasyonu boyunca kilidi koru
        if (lastDmVideoClickTime > 0L && now - lastDmVideoClickTime < DM_VIDEO_CLICK_GRACE_MS) {
            activateStickyDmLock(now)
            return true
        }

        // Kullanıcı kesin olarak DM dışındaki bir ana sekmeye (feed_tab, search_tab, clips_tab, profile_tab)
        // döndüyse DM kilidini temizle (1. DM videosu veya DM sohbet ekranı açıkken ASLA sıfırlama!)
        if (!isFirstDmVideoOpen &&
            !isStrictDmChatHeaderOrInbox(rootNode) &&
            !hasBottomMessageComposer(rootNode) &&
            isNonDmBottomBarSelected(service, rootNode) &&
            now - lastDmBackTimestamp >= POST_BACK_LOCK_GRACE_MS
        ) {
            isDmSessionLocked = false
            lastDmScreenTimestamp = 0L
            dmStickyLockUntil = 0L
            lastDmVideoClickTime = 0L
            resetSession()
            return false
        }

        return isStickyDmLockActive(now)
    }

    private enum class ClickIntent { NONE, ENTER_DM, LEAVE_DM }

    private fun detectClickedTabOrDmEntry(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): ClickIntent {
        val srcId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (srcId.contains("action_bar_inbox") ||
            srcId.contains("direct_tab") ||
            srcId.contains("direct_inbox") ||
            srcId.contains("row_inbox") ||
            srcId.contains("direct_thread")
        ) {
            return ClickIntent.ENTER_DM
        }
        if (NON_DM_MAIN_TABS.any { srcId.endsWith(":id/$it") || srcId.contains(it) }) {
            return ClickIntent.LEAVE_DM
        }

        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        val srcRect = Rect()
        event.source?.getBoundsInScreen(srcRect)
        val inBottomBar = screenHeight > 0 && srcRect.height() > 0 && srcRect.exactCenterY() >= screenHeight * 0.82f

        val labels = ArrayList<String>(4)
        event.source?.contentDescription?.toString()?.let { labels.add(it) }
        event.source?.text?.toString()?.let { labels.add(it) }
        event.contentDescription?.toString()?.let { labels.add(it) }
        for (t in event.text) {
            t?.toString()?.let { labels.add(it) }
        }

        for (raw in labels) {
            val normalized = raw.trim().lowercase()
                .replace(", seçildi", "")
                .replace(", seçili değil", "")
                .replace(", selected", "")
                .replace(", not selected", "")
                .replace(", sekme", "")
                .replace(", tab", "")
                .trim()
            if (normalized.isEmpty()) continue
            if (DM_ENTRY_LABELS.any { normalized == it || normalized.startsWith("$it,") || normalized.startsWith("$it ") }) {
                return ClickIntent.ENTER_DM
            }
            if (inBottomBar && NON_DM_TAB_LABELS.contains(normalized)) {
                return ClickIntent.LEAVE_DM
            }
        }
        return ClickIntent.NONE
    }

    private fun isStrictDmChatHeaderOrInbox(rootNode: AccessibilityNodeInfo): Boolean {
        if (hasAnyVisibleNativeId(rootNode, DM_CHAT_HEADER_IDS)) {
            return true
        }
        if (InstagramCommon.isDmChatConversation(rootNode)) {
            return true
        }
        return isDmInboxScreen(rootNode)
    }

    internal fun hasDmVideoReplyBar(rootNode: AccessibilityNodeInfo): Boolean {
        return Companion.hasDmVideoReplyBar(rootNode)
    }

    private fun hasBottomMessageComposer(rootNode: AccessibilityNodeInfo): Boolean {
        if (hasDmVideoReplyBar(rootNode)) {
            return true
        }
        val h = NodeUtils.windowHeight(rootNode)
        if (h > 0) {
            val rect = Rect()
            val hasComposerEditText = NodeUtils.anyNodeMatches(rootNode) { node ->
                if (!node.isVisibleToUser) return@anyNodeMatches false
                val cls = node.className?.toString() ?: ""
                if (!cls.contains("EditText", ignoreCase = true)) return@anyNodeMatches false
                node.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0 || rect.exactCenterY() < h * 0.78f) {
                    return@anyNodeMatches false
                }
                val combined = "${node.text ?: ""} ${node.contentDescription ?: ""}".lowercase()
                !combined.contains("ara") && !combined.contains("search") &&
                    !combined.contains("yorum") && !combined.contains("comment")
            }
            if (hasComposerEditText) return true
        }
        return false
    }

    private fun isDmInboxScreen(rootNode: AccessibilityNodeInfo): Boolean {
        if (hasAnyVisibleNativeId(rootNode, DM_INBOX_NATIVE_IDS)) {
            return true
        }
        if (isAnyNonDmMainTabSelected(rootNode)) {
            return false
        }
        return NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.20f,
            "mesajlar", "messages", "istekler", "requests", "yeni mesaj", "new message"
        )
    }

    private fun isNonDmBottomBarSelected(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo
    ): Boolean {
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        val bottomVisible = InstagramCommon.isNativeBottomBarOnScreen(rootNode, screenHeight) ||
            InstagramCommon.hasVisibleBottomBar(rootNode, service)
        if (!bottomVisible) return false
        return isAnyNonDmMainTabSelected(rootNode)
    }

    private fun isAnyNonDmMainTabSelected(rootNode: AccessibilityNodeInfo): Boolean {
        for (id in NON_DM_MAIN_TABS) {
            val nodes = try {
                rootNode.findAccessibilityNodeInfosByViewId(PKG + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (n.isVisibleToUser && NodeUtils.isNodeSelected(n)) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * DM 1. videosu izlenirken sabit kalan, 2. videoya geçildiği an kesin değişen
     * yazar kullanıcı adı / profil kimliğini çıkarır (süre sayacı, beğeni sayısı,
     * ilerleme çubuğu ve genel buton etiketlerini kesin olarak yok sayar).
     */
    private fun extractStableDmVideoIdentity(rootNode: AccessibilityNodeInfo): String? {
        // 1. Öncelik: Yerel yazar adı View ID'leri (<0.5ms IPC)
        for (id in AUTHOR_IDENTITY_IDS) {
            val nodes = try {
                rootNode.findAccessibilityNodeInfosByViewId(PKG + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (!n.isVisibleToUser) continue
                val candidate = normalizeIdentityCandidate(n.text?.toString() ?: n.contentDescription?.toString())
                if (candidate != null) return candidate
            }
        }

        // 2. Öncelik: Obfuscated/Litho Reels sol-alt yazar / profil etiketi taraması
        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = winRect.height()
        if (w <= 0 || h <= 0) return null

        val rect = Rect()
        var profileDescCandidate: String? = null
        var captionCandidate: String? = null

        NodeUtils.findNode(rootNode) { node ->
            if (!node.isVisibleToUser) return@findNode false
            val cls = node.className?.toString() ?: ""
            if (cls.contains("SeekBar", ignoreCase = true) ||
                cls.contains("ProgressBar", ignoreCase = true) ||
                cls.contains("EditText", ignoreCase = true)
            ) {
                return@findNode false
            }

            node.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) return@findNode false
            val cy = rect.exactCenterY()
            // Sol-alt yazar ve açıklama bölgesi (sağ aksiyon sütunu ve alt yanıt kutusu hariç)
            if (rect.left >= w * 0.65f || cy < h * 0.52f || cy > h * 0.90f) {
                return@findNode false
            }

            val rawDesc = node.contentDescription?.toString()?.trim() ?: ""
            val lowerDesc = rawDesc.lowercase()
            if (profileDescCandidate == null && rawDesc.length >= 4 && (
                    lowerDesc.contains("profil fotoğrafı") ||
                        lowerDesc.contains("profile picture") ||
                        lowerDesc.contains("profiline git") ||
                        lowerDesc.contains("go to profile") ||
                        lowerDesc.contains("kullanıcısının profili")
                    )
            ) {
                profileDescCandidate = rawDesc.take(48)
                return@findNode true
            }

            val rawText = node.text?.toString()?.trim() ?: ""
            if (captionCandidate == null) {
                val normalized = normalizeIdentityCandidate(rawText)
                if (normalized != null) {
                    captionCandidate = normalized
                }
            }
            false
        }

        return profileDescCandidate ?: captionCandidate
    }

    private fun normalizeIdentityCandidate(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace("\n", " ").replace(Regex("\\s+"), " ")
        if (cleaned.length < 3) return null
        val lower = cleaned.lowercase()
        if (GENERIC_OVERLAY_WORDS.any { lower == it || lower.startsWith("$it ") || lower.startsWith("$it,") }) {
            return null
        }
        // Süre sayaçlarını (0:12), saf sayıları (12,4B / 452) ve sayaç metinlerini dışla
        if (cleaned.first().isDigit() ||
            lower.contains("beğeni") || lower.contains("likes") ||
            lower.contains("görüntüleme") || lower.contains("views") ||
            Regex("\\d+:\\d+").containsMatchIn(cleaned)
        ) {
            return null
        }
        return cleaned.take(36)
    }

    /**
     * DM videosunda aşağı veya yukarı kaydırmayı (yön fark etmeksizin) yakalar;
     * yatay kaydırma, ilerleme çubuğu (SeekBar) ve metin kaymalarını reddeder.
     */
    private fun isDmSwipeScrollEvent(event: AccessibilityEvent): Boolean {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return false
        val srcCls = event.className?.toString() ?: ""
        if (srcCls.contains("Horizontal", ignoreCase = true) ||
            srcCls.contains("TextView", ignoreCase = true) ||
            srcCls.contains("SeekBar", ignoreCase = true) ||
            srcCls.contains("ProgressBar", ignoreCase = true) ||
            srcCls.contains("EditText", ignoreCase = true)
        ) {
            return false
        }

        val srcId = event.source?.viewIdResourceName?.lowercase() ?: ""
        if (srcId.contains("message_list") || srcId.contains("thread") || srcId.contains("inbox") || srcId.contains("comment")) {
            return false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dy = event.scrollDeltaY
            val dx = event.scrollDeltaX
            if (dy != 0) return true
            if (dx != 0) return false
        }

        if (event.scrollY != 0) return true
        if (event.scrollX != 0) return false

        // Sayfa indeksi değişimi (yön fark etmeksizin aşağı/yukarı)
        if (event.fromIndex >= 0 && event.toIndex >= 0 && event.fromIndex != event.toIndex) {
            return true
        }
        if (event.fromIndex >= 0 && initialScrollIndex >= 0 && event.fromIndex != initialScrollIndex) {
            return true
        }
        if (event.toIndex >= 0 && initialScrollIndex >= 0 && event.toIndex != initialScrollIndex) {
            return true
        }

        // Boş yerleşim olaylarını (scrollDeltaY == 0, scrollY == 0 ve indeks değişimi yok) kesinlikle reddet!
        return false
    }

    private fun isHorizontalSwipeEvent(event: AccessibilityEvent): Boolean {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return false
        val srcCls = event.className?.toString() ?: ""
        if (srcCls.contains("SeekBar", ignoreCase = true) ||
            srcCls.contains("ProgressBar", ignoreCase = true) ||
            srcCls.contains("EditText", ignoreCase = true)
        ) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dx = abs(event.scrollDeltaX)
            val dy = abs(event.scrollDeltaY)
            // Küçük parmak titremelerini (jitter) yok say, yalnızca gerçek yatay sayfa kaydırmasını yakala
            if (dx >= 40 && dx > dy * 2) return true
            if (dy > dx && dy > 0) return false
        }
        return abs(event.scrollX) >= 40 && event.scrollY == 0
    }

    private fun hasAnyVisibleNativeId(root: AccessibilityNodeInfo, ids: Array<String>): Boolean {
        val rect = Rect()
        for (id in ids) {
            val nodes = try {
                root.findAccessibilityNodeInfosByViewId(PKG + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0) {
                    return true
                }
            }
        }
        return false
    }

    private fun performCentralBack(service: AccessibilityService, reason: String) {
        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack(reason, "Instagram Reels")
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("Instagram Reels")
            }
        }
    }

    private fun resetSession() {
        isFirstDmVideoOpen = false
        firstVideoOpenedAt = 0L
        initialVideoIdentity = null
        initialScrollIndex = -1
    }

    fun reset() {
        isDmSessionLocked = false
        lastDmScreenTimestamp = 0L
        dmStickyLockUntil = 0L
        lastDmVideoClickTime = 0L
        lastDmBackTimestamp = 0L
        resetSession()
    }
}
