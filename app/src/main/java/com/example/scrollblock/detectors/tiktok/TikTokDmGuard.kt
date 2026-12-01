package com.example.scrollblock.detectors.tiktok

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.detectors.instagram.InstagramCommon
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService

/**
 * 9. TikTokDmGuard:
 *  - TikTok Gelen Kutusu (Inbox) ve DM sohbetlerinden açılan videoları izole olarak yönetir.
 *  - DM Oturum Kilidi ([isDmSessionLocked]):
 *      * Kullanıcı Gelen Kutusu / DM Sohbeti ekranına girdiği an true olur.
 *      * Aktifken TikTokFeedGuard tamamen pasif kalır (tek bir BACK bile göndermez).
 *      * Yalnızca kullanıcı alt gezinme çubuğundaki "Ana Sayfa"/"Home",
 *        "Keşfet"/"Arkadaşlar"/"Friends" veya "Profil"/"Profile" sekmelerinden
 *        birine tıkladığında false olur.
 *  - BlockPreferences.isTikTokDmVideosAllowedSync() ("pref_tiktok_dm_videos_allowed", varsayılan: false) değerini okur:
 *      * Ayar KAPALI (false) ise: 1. videoya bile izin vermez; 0ms'de merkezi 900ms kilidi üzerinden
 *        yalnızca 1 kez GLOBAL_ACTION_BACK atar ve doğrudan DM sohbetine döndürür.
 *      * Ayar AÇIK (true) ise: 1. video açıldığında [dmFirstVideoAllowedConsumed] = true yapar ve
 *        videonun sonuna kadar kesintisiz izlenmesine izin verir. TYPE_WINDOW_CONTENT_CHANGED
 *        (süre sayacı, ilerleme çubuğu, beğeni değişimi) olaylarında ASLA geri atmaz!
 *        Yalnızca kullanıcı parmağıyla dikey kaydırdığında (TYPE_VIEW_SCROLLED + dikey eksen)
 *        merkezi kilit üzerinden 1 kez GLOBAL_ACTION_BACK gönderir ve DM sohbetine döndürür.
 */
class TikTokDmGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "TikTokDmGuard"
        private const val GRACE_MS = 250L
        private const val DM_RECENT_WINDOW_MS = 2000L
        private const val DM_STICKY_LOCK_MS = 12_000L
        private const val DM_VIDEO_CLICK_GRACE_MS = 1200L
        private const val POST_BACK_LOCK_GRACE_MS = 1800L

        private val INBOX_TAB_LABELS = listOf("gelen kutusu", "inbox", "mesajlar", "messages")
        private val EXIT_DM_TAB_LABELS = listOf(
            "ana sayfa", "home",
            "keşfet", "discover",
            "arkadaşlar", "friends",
            "profil", "profile"
        )

        private val DM_CHAT_IDS = arrayOf(
            "chat_title_bar", "im_chat_title_bar", "msg_edit_text", "chat_input_et",
            "message_composer", "im_title", "im_message", "et_message", "send_btn",
            "chat_room", "conversation_title", "chat_recycler_view", "im_chat", "chat_list"
        )

        private val DM_INBOX_IDS = arrayOf(
            "inbox_recycler_view", "im_session_list", "notification_list"
        )

        private val DM_COMPOSER_PHRASES = arrayOf(
            "mesaj gönder",
            "mesaj yaz",
            "mesaj...",
            "send a message",
            "message...",
            "bir mesaj yaz",
            "write a message",
            "yanıtla",
            "reply..."
        )

        @Volatile
        var isDmSessionLocked: Boolean = false
            internal set

        @Volatile
        var lastDmActiveTime: Long = 0L
            internal set

        @Volatile
        var dmStickyLockUntil: Long = 0L
            internal set

        fun markDmSessionActive() {
            val now = SystemClock.uptimeMillis()
            isDmSessionLocked = true
            lastDmActiveTime = now
            dmStickyLockUntil = now + DM_STICKY_LOCK_MS
        }

        fun isRecentlyInDm(): Boolean {
            val now = SystemClock.uptimeMillis()
            val ts = lastDmActiveTime
            return (ts > 0L && (now - ts <= DM_RECENT_WINDOW_MS)) ||
                (dmStickyLockUntil > 0L && now < dmStickyLockUntil)
        }

        private val CREATION_UPLOAD_VIEW_IDS = arrayOf(
            "publish_container",
            "video_publish",
            "creation_container",
            "record_button",
            "album_selector",
            "video_edit_container"
        )

        /**
         * TikTok video yükleme, galeri seçimi, düzenleme ve paylaşım ekranı koruması.
         * Ana akış metinleriyle çakışmayı önlemek için YALNIZCA kesin native viewId kontrolü yapar.
         */
        fun isTikTokCreationOrUploadScreen(rootNode: AccessibilityNodeInfo): Boolean {
            return NodeUtils.hasVisibleViewId(rootNode, *CREATION_UPLOAD_VIEW_IDS)
        }

        /**
         * TikTokFeedGuard tarafından da çağrılabilen hızlı DM sohbet/gelen kutusu ön kontrolü.
         * Ana akış açılışında yanlış pozitif üretmemek için YALNIZCA kesin DM chat/inbox ID'lerini kontrol eder.
         */
        fun isDmScreenQuickCheck(rootNode: AccessibilityNodeInfo): Boolean {
            if (NodeUtils.hasVisibleTextInRegion(rootNode, 0f, 0.22f, "sizin için", "for you", "takip edilenler", "following")) {
                return false
            }
            if (NodeUtils.hasVisibleViewId(rootNode, *DM_CHAT_IDS)) return true
            if (NodeUtils.hasVisibleViewId(rootNode, *DM_INBOX_IDS)) return true
            return false
        }

        /**
         * Ekranda tam ekran TikTok video katmanı (ViewPager/SurfaceView/TextureView/VideoView veya
         * sağ kenardaki beğen + yorum/paylaş aksiyon sütunu) olup olmadığını kontrol eder.
         */
        private fun hasFullscreenVideoLayer(rootNode: AccessibilityNodeInfo): Boolean {
            val winRect = Rect()
            rootNode.getBoundsInScreen(winRect)
            val w = winRect.width()
            val h = winRect.height()
            if (w <= 0 || h <= 0) return false

            var likeFound = false
            var commentOrShareFound = false
            var hasFullscreenPlayer = false
            val rect = Rect()

            NodeUtils.findNode(rootNode) { node ->
                if (!node.isVisibleToUser) return@findNode false
                node.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0) return@findNode false

                val vid = node.viewIdResourceName?.lowercase() ?: ""
                val isVideoId = vid.contains("feed_view_pager") ||
                    vid.contains("vertical_view_pager") ||
                    vid.contains("slide_switch") ||
                    vid.contains("video_container") ||
                    vid.contains("player_view") ||
                    vid.contains("video_surface") ||
                    vid.contains("video_view") ||
                    vid.contains("media_container")
                if (isVideoId && rect.width() >= w * 0.75f && rect.height() >= h * 0.65f) {
                    hasFullscreenPlayer = true
                    return@findNode true
                }

                val cls = node.className?.toString() ?: ""
                if (rect.width() >= w * 0.80f && rect.height() >= h * 0.65f && (
                        cls.contains("ViewPager", ignoreCase = true) ||
                            cls.contains("SurfaceView", ignoreCase = true) ||
                            cls.contains("TextureView", ignoreCase = true) ||
                            cls.contains("VideoView", ignoreCase = true)
                        )
                ) {
                    hasFullscreenPlayer = true
                    return@findNode true
                }

                if (rect.left >= w * 0.70f && rect.exactCenterY() in (h * 0.25f)..(h * 0.88f)) {
                    val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                    val text = node.text?.toString()?.lowercase() ?: ""
                    val combined = "$desc $text"
                    if (combined.contains("beğen") || combined.contains("like")) {
                        likeFound = true
                    }
                    if (combined.contains("yorum") || combined.contains("comment") ||
                        combined.contains("paylaş") || combined.contains("share")
                    ) {
                        commentOrShareFound = true
                    }
                }
                likeFound && commentOrShareFound
            }

            return hasFullscreenPlayer || (likeFound && commentOrShareFound)
        }

        /**
         * Kesin DM sohbet ekranı tespiti (altta gerçek EditText mesaj kutusu VEYA üst sol geri oku + kullanıcı adı).
         * YALNIZCA tam ekran video katmanı YOKKEN true döner; böylece tam ekran DM videosu asla sohbet sanılmaz!
         */
        internal fun hasBottomChatEditTextOrTopChatHeader(rootNode: AccessibilityNodeInfo): Boolean {
            if (hasFullscreenVideoLayer(rootNode)) return false
            val h = NodeUtils.windowHeight(rootNode)
            if (h <= 0) return false
            val winRect = Rect()
            rootNode.getBoundsInScreen(winRect)
            val w = winRect.width()
            val rect = Rect()

            val hasBottomEditText = NodeUtils.anyNodeMatches(rootNode) { node ->
                if (!node.isVisibleToUser) return@anyNodeMatches false
                val cls = node.className?.toString() ?: ""
                if (!cls.contains("EditText", ignoreCase = true)) return@anyNodeMatches false
                node.getBoundsInScreen(rect)
                rect.width() > 0 && rect.height() > 0 && rect.exactCenterY() >= h * 0.76f
            }
            if (hasBottomEditText) return true

            if (w > 0) {
                var hasTopLeftBack = false
                var hasTopUsername = false
                NodeUtils.findNode(rootNode) { node ->
                    if (!node.isVisibleToUser) return@findNode false
                    node.getBoundsInScreen(rect)
                    if (rect.width() <= 0 || rect.height() <= 0 || rect.top > h * 0.14f) {
                        return@findNode false
                    }
                    val text = node.text?.toString()?.trim() ?: ""
                    val desc = node.contentDescription?.toString()?.trim() ?: ""
                    val lowerText = text.lowercase()
                    val lowerDesc = desc.lowercase()

                    if (!hasTopLeftBack && rect.left <= w * 0.18f &&
                        (lowerDesc == "geri" || lowerDesc == "back" || lowerText == "geri" || lowerText == "back")
                    ) {
                        hasTopLeftBack = true
                    }
                    if (!hasTopUsername && rect.left >= w * 0.12f && rect.right <= w * 0.85f &&
                        text.length >= 2 &&
                        lowerText != "sizin için" && lowerText != "for you" &&
                        lowerText != "takip edilenler" && lowerText != "following" &&
                        lowerText != "arkadaşlar" && lowerText != "friends"
                    ) {
                        hasTopUsername = true
                    }
                    hasTopLeftBack && hasTopUsername
                }
                if (hasTopLeftBack && hasTopUsername) return true
            }
            return false
        }

        private fun hasBottomDmPhraseOrHint(rootNode: AccessibilityNodeInfo): Boolean {
            val h = NodeUtils.windowHeight(rootNode)
            if (h <= 0) return false
            val rect = Rect()
            return NodeUtils.anyNodeMatches(rootNode) { node ->
                if (!node.isVisibleToUser) return@anyNodeMatches false
                node.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0 || rect.exactCenterY() < h * 0.76f) {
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
                DM_COMPOSER_PHRASES.any { combined.contains(it) }
            }
        }
    }

    private var dmFirstVideoAllowedConsumed: Boolean = false
    private var sessionStartedAt: Long = 0L
    private var initialScrollIndex: Int = -1
    private var lastDmBackTimestamp: Long = 0L
    private var lastDmVideoClickTime: Long = 0L
    private var lastExitDmClickTime: Long = 0L

    private fun activateStickyDmLock(now: Long) {
        isDmSessionLocked = true
        lastDmActiveTime = now
        if (preferences.isTikTokDmVideosAllowedSync()) {
            dmStickyLockUntil = now + DM_STICKY_LOCK_MS
        } else {
            dmStickyLockUntil = maxOf(dmStickyLockUntil, now + DM_RECENT_WINDOW_MS)
        }
    }

    private fun clearStickyDmLock() {
        isDmSessionLocked = false
        lastDmActiveTime = 0L
        dmStickyLockUntil = 0L
        lastDmVideoClickTime = 0L
        resetSession()
    }

    private fun isStickyDmLockActive(now: Long): Boolean {
        return isDmSessionLocked || (dmStickyLockUntil > 0L && now < dmStickyLockUntil) || isRecentlyInDm()
    }

    fun isDmModeActive(service: AccessibilityService, rootNode: AccessibilityNodeInfo): Boolean {
        val now = SystemClock.uptimeMillis()

        // Kullanıcı az önce Ana Sayfa / Profil / Keşfet sekmesine tıkladıysa, eski Gelen Kutusu karesi
        // DM kilidini yeniden kurmasın (1500ms boyunca DM modunu kapalı tut -> TikTokFeedGuard anında devralır!)
        if (lastExitDmClickTime > 0L && (now - lastExitDmClickTime < 1500L)) {
            return false
        }

        val inVideoClickTransition = lastDmVideoClickTime > 0L && (now - lastDmVideoClickTime < DM_VIDEO_CLICK_GRACE_MS)

        // Üstte "Sizin İçin" / "For You" / "Takip Edilenler" / "Following" görünüyorsa %100 TikTok Ana Akışındayız!
        // (DM sohbeti ve tam ekran DM videosunda bu üst sekmeler ASLA bulunmaz -> hasBottomBar şartı olmadan DM kilidini temizle!)
        if (!inVideoClickTransition &&
            !isStrictDmChatHeaderOrList(rootNode) &&
            !isDmInboxScreen(rootNode) &&
            !hasDmQuickReplyBar(rootNode) &&
            NodeUtils.hasVisibleTextInRegion(rootNode, 0f, 0.32f, "sizin için", "for you", "takip edilenler", "following")
        ) {
            clearStickyDmLock()
            return false
        }

        // 1. DM videosu tam ekranda oynarken oturum kilidini ASLA sıfırlama!
        if (dmFirstVideoAllowedConsumed) {
            activateStickyDmLock(now)
            return true
        }

        if (inVideoClickTransition) {
            activateStickyDmLock(now)
            return true
        }

        val tabState = inspectBottomBarState(service, rootNode)

        if (tabState.hasBottomBar) {
            if (tabState.exitTabSelected) {
                clearStickyDmLock()
                return false
            }
            if (tabState.inboxSelected || isDmInboxScreen(rootNode)) {
                activateStickyDmLock(now)
                resetSession()
                return true
            }
            return isStickyDmLockActive(now)
        }

        // DM sohbet veya gelen kutusu ekranındaysak videoya tıklamadan ÖNCE kilidi aç
        if (isDmConversationScreen(rootNode) || isDmInboxScreen(rootNode) || hasDmQuickReplyBar(rootNode)) {
            activateStickyDmLock(now)
            return true
        }
        return isStickyDmLockActive(now)
    }

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): Boolean {
        if (!preferences.isTikTokEnabledSync()) {
            reset()
            return false
        }

        // + (Oluştur / Create) veya alt bar sekme tıklamalarını takip et
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            TikTokFeedGuard.updateCreationGraceFromClick(service, rootNode, event)
        }

        // + butonuna basıldıktan sonraki 3 dakika boyunca (veya alt sekmeye tekrar basılana kadar)
        // TikTok video yükleme/galeri/düzenleme ekranları %100 serbest!
        if (SystemClock.uptimeMillis() < TikTokFeedGuard.creationGraceUntil) {
            return false
        }

        // Video yükleme / galeri / düzenleme / kapak seçimi / paylaşım ekranlarında kesinlikle müdahale etme!
        if (isTikTokCreationOrUploadScreen(rootNode)) {
            return false
        }

        // Ana akış açılışında (MainActivity / AwemeHostActivity) üstte "Sizin İçin" / "For You"
        // görünüyorsa eski oturumdan kalan DM kilidini sıfırla ki TikTokFeedGuard Gelen Kutusu'na geçirebilsin!
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val clsName = event.className?.toString() ?: ""
            if (clsName.contains("MainActivity", ignoreCase = true) ||
                clsName.contains("AwemeHostActivity", ignoreCase = true)
            ) {
                val forYouAtTop = !isStrictDmChatHeaderOrList(rootNode) &&
                    !isDmInboxScreen(rootNode) &&
                    NodeUtils.hasVisibleTextInRegion(rootNode, 0f, 0.32f, "sizin için", "for you")
                if (forYouAtTop) {
                    clearStickyDmLock()
                    return false
                }
            }
        }

        val now = SystemClock.uptimeMillis()

        // 0ms ULTRA-HIZLI DM 2. VİDEO KAYDIRMA YAKALAYICI:
        // 1. DM videosu açıkken ve 250ms açılış penceresi dolduktan sonra dikey TYPE_VIEW_SCROLLED
        // geldiği an (sohbette değilsek) 1 kez GLOBAL_ACTION_BACK ile doğrudan DM sohbetine dön!
        if (dmFirstVideoAllowedConsumed && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (isStrictDmChatHeaderOrList(rootNode)) {
                isDmSessionLocked = true
                lastDmActiveTime = now
                resetSession()
                return true
            }
            if (now - sessionStartedAt <= GRACE_MS) {
                if (initialScrollIndex < 0 && event.fromIndex >= 0) {
                    initialScrollIndex = event.fromIndex
                }
                return true
            }
            if (isVerticalScrollEvent(event)) {
                lastDmBackTimestamp = now
                lastDmActiveTime = now
                performCentralBack(service, "TikTokDmGuard: DM 2. videoya dikey kaydırma engellendi -> DM sohbetine dön")
                resetSession() // dmFirstVideoAllowedConsumed sıfırlanır; isDmSessionLocked TRUE kalır!
                return true
            }
            return true
        }

        // 0. Alt gezinme çubuğu sekme tıklamalarını ve DM içi video tıklamasını anında yakala (12sn yapışkan kilit)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val clickedTab = detectClickedBottomTab(service, rootNode, event)
            if (clickedTab == ClickedTab.EXIT_DM) {
                lastExitDmClickTime = now
                clearStickyDmLock()
                Log.i(TAG, "TikTok DM oturum kilidi kaldırıldı (Ana Sayfa / Keşfet / Friends / Profil tıklandı).")
                return false
            }
            if (clickedTab == ClickedTab.INBOX) {
                lastExitDmClickTime = 0L
                activateStickyDmLock(now)
                resetSession()
                Log.i(TAG, "TikTok DM yapışkan oturum kilidi ÖNCEDEN AKTİF (Gelen Kutusu tıklandı).")
                return true
            }
            // DM sohbeti veya gelen kutusu içindeki bir videoya tıklanırsa 12sn yapışkan kilidi yenile!
            if (isStickyDmLockActive(now) ||
                isStrictDmChatHeaderOrList(rootNode) ||
                isDmConversationScreen(rootNode) ||
                isDmInboxScreen(rootNode)
            ) {
                lastDmVideoClickTime = now
                activateStickyDmLock(now)
            }
        }

        // 1. Üstte "Sizin İçin" / "For You" / "Takip Edilenler" / "Following" görünüyorsa %100 Ana Akıştayız:
        //    hasBottomBar şartına takılmadan eski DM kilidini temizle ki TikTokFeedGuard anında Gelen Kutusu'na geçirsin!
        val inVideoClickTransition = lastDmVideoClickTime > 0L && (now - lastDmVideoClickTime < DM_VIDEO_CLICK_GRACE_MS)
        if (!inVideoClickTransition &&
            !isStrictDmChatHeaderOrList(rootNode) &&
            !isDmInboxScreen(rootNode) &&
            !hasDmQuickReplyBar(rootNode) &&
            NodeUtils.hasVisibleTextInRegion(rootNode, 0f, 0.32f, "sizin için", "for you", "takip edilenler", "following")
        ) {
            clearStickyDmLock()
            return false
        }

        // Alt gezinme çubuğu görünüyorsa sekme durumunu kontrol et (tam ekran DM videosu açıkken ASLA sıfırlama!)
        val tabState = inspectBottomBarState(service, rootNode)
        if (tabState.hasBottomBar && !dmFirstVideoAllowedConsumed && !inVideoClickTransition) {
            if (tabState.exitTabSelected) {
                clearStickyDmLock()
                return false // Kullanıcı kesin olarak DM dışı ana sekmeye geçti -> TikTokFeedGuard anında devralır!
            }
            if (lastExitDmClickTime > 0L && (now - lastExitDmClickTime < 1500L)) {
                return false
            }
            if (tabState.inboxSelected || isDmInboxScreen(rootNode)) {
                activateStickyDmLock(now)
                resetSession()
                return true // Gelen Kutusu ekranında olayı tüket -> TikTokFeedGuard asla çalışmaz!
            }
            return isStickyDmLockActive(now)
        }

        // 2. ÖNCE Tam ekran TikTok video oynatıcısı açık mı kontrol et (sohbet kontrolünün ÜSTÜNDE!)
        val isVideoPlaying = isTikTokVideoPlaying(rootNode, event, hasBottomBar = tabState.hasBottomBar)

        if (isVideoPlaying) {
            val openedFromDm = isStickyDmLockActive(now) || hasDmQuickReplyBar(rootNode)
            if (!openedFromDm) {
                return false
            }

            // DM video oynatılırken oturum kilidi ve 12sn yapışkan kilit kesinlikle aktif kalır
            activateStickyDmLock(now)

            // KESİN KURAL: UI ile birebir aynı BlockPreferences getter'ını oku ("pref_tiktok_dm_videos_allowed")
            val allowFirst = preferences.isTikTokDmVideosAllowedSync()

            // DURUM 1: Ayar KAPALI (false) ise -> 1. videoya bile izin verme, 0ms'de 1x merkezi BACK at!
            if (!allowFirst) {
                resetSession()
                lastDmBackTimestamp = now
                lastDmActiveTime = now
                performCentralBack(service, "TikTokDmGuard: DM izni KAPALI (0ms geri -> DM sohbetine dön)")
                return true
            }

            // DURUM 2: Ayar AÇIK (true) ise -> 1. videoya 1. TIKLAMADA KESİNLİKLE İZİN VER!
            if (!dmFirstVideoAllowedConsumed) {
                // Kapanış animasyonu karelerinde (performCentralBack sonrası 750ms) tekrar 1. video oturumu başlatma!
                if (lastDmBackTimestamp > 0L && (now - lastDmBackTimestamp < 750L)) {
                    return true
                }
                dmFirstVideoAllowedConsumed = true
                sessionStartedAt = now
                initialScrollIndex = if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED && event.fromIndex >= 0) {
                    event.fromIndex
                } else {
                    -1
                }
                Log.i(TAG, "TikTok DM 1. Video İzni Başladı (1. tıklama başarılı, TikTokFeedGuard bloke edildi)")
                return true // Olayı sahiplen: TikTokFeedGuard kesinlikle devreye girmesin
            }

            // KESİN KURAL: TYPE_WINDOW_CONTENT_CHANGED (süre sayacı, ilerleme çubuğu, beğeni artışı vb.)
            // olaylarında ASLA geri atma! Yalnızca 250ms sonrası gerçek dikey TYPE_VIEW_SCROLLED kaydırmasında geri at!
            if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) {
                return true
            }

            if (now - sessionStartedAt <= GRACE_MS) {
                if (initialScrollIndex < 0 && event.fromIndex >= 0) {
                    initialScrollIndex = event.fromIndex
                }
                return true
            }

            if (isVerticalScrollEvent(event)) {
                lastDmBackTimestamp = now
                lastDmActiveTime = now
                performCentralBack(service, "TikTokDmGuard: DM 2. videoya dikey kaydırma engellendi -> DM sohbetine dön")
                resetSession() // dmFirstVideoAllowedConsumed sıfırlanır; isDmSessionLocked TRUE kalır!
                return true
            }

            return true // 1. video kesintisiz izlenmeye devam ediyor
        }

        // 3. Video oynatıcı KAPALIYKEN DM sohbet ekranı veya Gelen Kutusu ekranı -> kilidi aktif tut ve olayı tüket!
        if (isStrictDmChatHeaderOrList(rootNode) ||
            hasBottomChatEditTextOrTopChatHeader(rootNode) ||
            isDmConversationScreen(rootNode) ||
            isDmInboxScreen(rootNode)
        ) {
            activateStickyDmLock(now)
            resetSession()
            return true
        }

        return isStickyDmLockActive(now)
    }

    private enum class ClickedTab {
        NONE, INBOX, EXIT_DM
    }

    private data class BottomBarState(
        val hasBottomBar: Boolean,
        val inboxSelected: Boolean,
        val exitTabSelected: Boolean
    )

    private fun detectClickedBottomTab(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent
    ): ClickedTab {
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        val candidates = ArrayList<String>(4)

        event.source?.let { src ->
            val rect = Rect()
            src.getBoundsInScreen(rect)
            val inBottomRegion = screenHeight <= 0 || rect.height() <= 0 || rect.exactCenterY() >= screenHeight * 0.80f
            if (inBottomRegion) {
                src.text?.toString()?.let { candidates.add(it) }
                src.contentDescription?.toString()?.let { candidates.add(it) }
            }
        }
        event.contentDescription?.toString()?.let { candidates.add(it) }
        for (t in event.text) {
            t?.toString()?.let { candidates.add(it) }
        }

        for (raw in candidates) {
            val normalized = normalizeTabLabel(raw)
            if (normalized.isEmpty()) continue
            if (matchesAnyTabLabel(normalized, EXIT_DM_TAB_LABELS)) {
                return ClickedTab.EXIT_DM
            }
            if (matchesAnyTabLabel(normalized, INBOX_TAB_LABELS)) {
                return ClickedTab.INBOX
            }
        }
        return ClickedTab.NONE
    }

    private fun inspectBottomBarState(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo
    ): BottomBarState {
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        if (screenHeight <= 0) return BottomBarState(false, false, false)

        val rect = Rect()
        val matchedTabs = HashSet<String>()
        var inboxSelected = false
        var exitTabSelected = false

        NodeUtils.findNode(rootNode) { node ->
            if (!node.isVisibleToUser) return@findNode false
            node.getBoundsInScreen(rect)
            val inBottom = rect.width() > 0 && rect.height() > 0 &&
                rect.top >= 0 && rect.top < screenHeight - 10 &&
                rect.bottom <= screenHeight + 16 &&
                rect.exactCenterY() >= screenHeight * 0.78f &&
                rect.exactCenterY() < screenHeight
            if (!inBottom) return@findNode false

            val raw = node.text?.toString() ?: node.contentDescription?.toString() ?: ""
            val normalized = normalizeTabLabel(raw)
            if (normalized.isEmpty()) return@findNode false

            when {
                matchesAnyTabLabel(normalized, INBOX_TAB_LABELS) -> {
                    matchedTabs.add("inbox")
                    if (NodeUtils.isNodeSelected(node)) {
                        inboxSelected = true
                    }
                }
                matchesAnyTabLabel(normalized, EXIT_DM_TAB_LABELS) -> {
                    matchedTabs.add(normalized.substringBefore(" ").substringBefore(","))
                    if (NodeUtils.isNodeSelected(node)) {
                        exitTabSelected = true
                    }
                }
            }
            false
        }

        val hasBottomBar = matchedTabs.size >= 2
        return BottomBarState(
            hasBottomBar = hasBottomBar,
            inboxSelected = hasBottomBar && inboxSelected,
            exitTabSelected = hasBottomBar && !inboxSelected && exitTabSelected
        )
    }

    private fun normalizeTabLabel(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(", seçildi", "")
            .replace(", seçili değil", "")
            .replace(", seçili", "")
            .replace(", selected", "")
            .replace(", not selected", "")
            .replace(", sekme", "")
            .replace(", tab", "")
            .trim()
    }

    private fun matchesAnyTabLabel(normalized: String, labels: List<String>): Boolean {
        return labels.any { kw ->
            normalized == kw ||
                normalized.startsWith("$kw,") ||
                normalized.startsWith("$kw ") ||
                normalized.startsWith("$kw\n")
        }
    }

    /**
     * Yalnızca gerçek dikey eksen kaydırmasını (video değiştirme jestini) doğrular.
     * Yatay kaydırma, ilerleme çubuğu (SeekBar) veya kayan metin (TextView) olaylarını reddeder.
     */
    private fun isVerticalScrollEvent(event: AccessibilityEvent): Boolean {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return false

        val srcCls = event.className?.toString() ?: ""
        if (srcCls.contains("Horizontal", ignoreCase = true) ||
            srcCls.contains("TextView", ignoreCase = true) ||
            srcCls.contains("SeekBar", ignoreCase = true) ||
            srcCls.contains("ProgressBar", ignoreCase = true)
        ) {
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

        if (event.fromIndex >= 0 && event.toIndex >= 0 && event.fromIndex != event.toIndex) {
            return true
        }
        if (event.fromIndex >= 0 && initialScrollIndex >= 0 && event.fromIndex != initialScrollIndex) {
            return true
        }

        // Boş yerleşim olaylarını (scrollDeltaY == 0, scrollY == 0 ve indeks değişimi yok) kesinlikle reddet!
        return false
    }

    private fun performCentralBack(service: AccessibilityService, reason: String) {
        lastDmBackTimestamp = SystemClock.uptimeMillis()
        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack(reason, "TikTok")
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("TikTok")
            }
        }
    }

    /**
     * Kesin DM sohbet başlığı / mesaj listesi kontrolü (tam ekran videoda ASLA bulunmaz).
     * Sohbet içindeki paylaşılan video önizleme balonunun tam ekran video sanılmasını %100 önler.
     */
    private fun isStrictDmChatHeaderOrList(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "chat_title_bar", "im_chat_title_bar", "chat_room", "conversation_title",
            "chat_recycler_view", "im_chat", "chat_list"
        )
    }

    private fun isDmInboxScreen(rootNode: AccessibilityNodeInfo): Boolean {
        if (NodeUtils.hasVisibleTextInRegion(rootNode, 0f, 0.22f, "sizin için", "for you", "takip edilenler", "following")) {
            return false
        }
        if (NodeUtils.hasVisibleViewId(rootNode, *DM_INBOX_IDS)) return true
        return NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.22f,
            "gelen kutusu", "inbox", "mesajlar", "messages", "etkinlikler", "activity"
        )
    }

    /**
     * DM sohbet ekranı tespiti (sadece video oynatıcı KAPALIYKEN çağrılır).
     * Obfuscated TikTok sürümleri için:
     *  - Alt kısımdaki EditText mesaj kutusunu,
     *  - "Mesaj gönder..." / "Send a message..." text/desc/hintText ifadelerini,
     *  - Üst sol geri oku ("Geri" / "Back") + kullanıcı adı başlığını tanır.
     */
    private fun isDmConversationScreen(rootNode: AccessibilityNodeInfo): Boolean {
        val hasId = NodeUtils.hasVisibleViewId(rootNode, *DM_CHAT_IDS)
        if (hasId) return true

        val h = NodeUtils.windowHeight(rootNode)
        if (h <= 0) return false
        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val rect = Rect()

        val hasBottomMessageInput = NodeUtils.anyNodeMatches(rootNode) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            val cls = node.className?.toString() ?: ""
            if (!cls.contains("EditText", ignoreCase = true)) return@anyNodeMatches false
            node.getBoundsInScreen(rect)
            rect.width() > 0 && rect.height() > 0 && rect.exactCenterY() >= h * 0.76f
        }
        if (hasBottomMessageInput) return true

        if (hasBottomDmPhraseOrHint(rootNode)) return true

        // Üst sol geri oku + üst başlıkta kullanıcı adı (sohbet başlığı) kontrolü
        if (w > 0) {
            var hasTopLeftBack = false
            var hasTopUsername = false
            NodeUtils.findNode(rootNode) { node ->
                if (!node.isVisibleToUser) return@findNode false
                node.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0 || rect.top > h * 0.14f) {
                    return@findNode false
                }
                val text = node.text?.toString()?.trim() ?: ""
                val desc = node.contentDescription?.toString()?.trim() ?: ""
                val lowerText = text.lowercase()
                val lowerDesc = desc.lowercase()

                if (!hasTopLeftBack && rect.left <= w * 0.18f &&
                    (lowerDesc == "geri" || lowerDesc == "back" || lowerText == "geri" || lowerText == "back")
                ) {
                    hasTopLeftBack = true
                }
                if (!hasTopUsername && rect.left >= w * 0.12f && rect.right <= w * 0.85f &&
                    text.length >= 2 &&
                    lowerText != "sizin için" && lowerText != "for you" &&
                    lowerText != "takip edilenler" && lowerText != "following" &&
                    lowerText != "arkadaşlar" && lowerText != "friends"
                ) {
                    hasTopUsername = true
                }
                hasTopLeftBack && hasTopUsername
            }
            if (hasTopLeftBack && hasTopUsername) return true
        }

        return false
    }

    private fun hasDmQuickReplyBar(rootNode: AccessibilityNodeInfo): Boolean {
        return hasBottomDmPhraseOrHint(rootNode)
    }

    internal fun hasBottomChatEditTextOrTopChatHeader(rootNode: AccessibilityNodeInfo): Boolean {
        return Companion.hasBottomChatEditTextOrTopChatHeader(rootNode)
    }

    private fun isTikTokVideoPlaying(
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent?,
        hasBottomBar: Boolean = false
    ): Boolean {
        val className = event?.className?.toString() ?: ""
        if (className.contains("AwemeDetailActivity", ignoreCase = true) ||
            className.contains("DetailActivity", ignoreCase = true)
        ) {
            return true
        }

        // Tam ekran video oynatıcı katmanı (sağ kenardaki beğen/yorum/paylaş veya tam ekran ViewPager/SurfaceView/VideoView)
        // görünüyorsa üstte geri oku veya altta "yanıtla"/"mesaj gönder" çubuğu olsa bile KESİNLİKLE true döndür!
        if (hasFullscreenVideoLayer(rootNode)) {
            return true
        }

        if (isStrictDmChatHeaderOrList(rootNode) || hasBottomChatEditTextOrTopChatHeader(rootNode)) {
            return false
        }

        // DM sohbetinden açılan tam ekran video: sohbet başlığı/mesaj listesi/EditText ve alt nav bar yokken,
        // altta hızlı yanıt kutusu ("yanıtla"/"mesaj gönder") ile tam ekran medya katmanı varsa %100 DM videosu!
        if (!hasBottomBar && !isDmInboxScreen(rootNode) && hasDmQuickReplyBar(rootNode)) {
            val hasChatEditTextOnly = NodeUtils.hasVisibleViewId(rootNode, "chat_input_et", "msg_edit_text", "et_message")
            if (!hasChatEditTextOnly) {
                return true
            }
        }

        return false
    }

    private fun resetSession() {
        dmFirstVideoAllowedConsumed = false
        sessionStartedAt = 0L
        initialScrollIndex = -1
    }

    fun reset() {
        isDmSessionLocked = false
        lastDmActiveTime = 0L
        dmStickyLockUntil = 0L
        lastDmVideoClickTime = 0L
        lastDmBackTimestamp = 0L
        lastExitDmClickTime = 0L
        resetSession()
    }
}
