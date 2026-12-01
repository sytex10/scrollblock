package com.example.scrollblock.detector.instagram

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.DetectionResult
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.detector.PlatformDetector
import com.example.scrollblock.preferences.BlockPreferences
import kotlin.math.abs

/**
 * Instagram Reels & Yorum Engelleyici (Tamamen İzole Modül - scrollblock/insta):
 *  - Bu klasördeki hiçbir değişiklik TikTok (scrollblock/tiktok) veya YouTube (scrollblock/yt) modüllerini etkilemez.
 *  - "Yorumları Engelle" AÇIK ise: Gönderi veya Reels yorum penceresi açıldığı an 1 kez GERİ basarak kapatır.
 *  - Alt bardaki Reels sekmesi seçiliyse -> Ana Sayfa sekmesine geçiş (uygulamadan ASLA ATMAZ).
 *  - Ana Sayfa akışı (alt bar gizlense bile normal kaydırma, gönderi/Reels izleme), Hikayeler,
 *    DM sohbet ekranı, Arama/Keşfet ızgarası ve Profil -> %100 SERBESTTİR ve ASLA GERİ BASMAZ.
 *  - Keşfet'ten (Explore) tıklandığında açılan Reels videoları ->
 *      * Alt bar görünürse Keşfet sekmesine tıklayarak ızgaraya döner (GERİ tuşu kullanmaz, uygulamadan atmaz).
 *      * Tam ekran ise yalnızca 1 kez GERİ basarak Keşfet ızgarasına döner (zincirleme GERİ basmaz).
 *  - DM sohbetinden tıklandığında açılan tam ekran Reels izleyicisi:
 *      * "DM İzni (Tek Video)" AÇIK ise: İlk video izlenebilir; bir sonraki videoya kaydırılınca 1 kez GERİ basar.
 *      * "DM İzni" KAPALI ise: Açıldığı an 1 kez GERİ basarak sohbete döndürür.
 */
class InstagramReelsDetector(
    private val preferences: BlockPreferences,
    private val singleReelGuard: InstagramSingleReelGuard = InstagramSingleReelGuard(),
    private val commentBlocker: InstagramCommentBlocker = InstagramCommentBlocker()
) : PlatformDetector {

    override val platformName: String = "Instagram Reels"
    override val packageNames: Set<String> = setOf("com.instagram.android")

    private enum class ActiveSection {
        HOME,
        PROFILE,
        EXPLORE,
        DM,
        REELS
    }

    private var activeSection: ActiveSection = ActiveSection.HOME

    /**
     * Tam ekran oynatıcıdan çıkmak için GERİ tuşuna basıldığında true olur.
     * Güvenli bir ekrana (DM sohbeti, Keşfet ızgarası veya alt bar) dönülene kadar
     * ikinci kez GERİ basılmasını engelleyerek uygulamadan atmayı %100 önler.
     */
    private var awaitingOverlayExit: Boolean = false
    private var awaitingOverlayExitTimestamp: Long = 0L
    private val overlayExitTimeoutMs: Long = 350L

    override fun matchesPackage(packageName: String): Boolean {
        return packageName.lowercase().contains("instagram")
    }

    override fun isEnabled(): Boolean =
        preferences.isInstagramEnabledSync() || preferences.isInstagramCommentsBlockedSync()

    override fun detectShortFeed(
        rootNode: AccessibilityNodeInfo?,
        event: AccessibilityEvent?
    ): DetectionResult {
        if (rootNode == null) return DetectionResult.notDetected(platformName)

        // ---- 0. YORUM KALKANI KONTROLÜ (Yorumları Engelle açıksa yorum penceresini kapat) ----
        commentBlocker.evaluate(rootNode, preferences.isInstagramCommentsBlockedSync())?.let { commentResult ->
            return commentResult
        }

        // Reels engelleme kapalıysa (sadece yorum engelleme açıksa) burada dur
        if (!preferences.isInstagramEnabledSync()) {
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // ---- KESİN GÜVENLİ: İÇERİK ÜRETME, KAMERA, REELS OLUŞTURMA, NOTLAR & MÜZİK EKRANLARI ----
        // Kullanıcı Reels eklerken, kamera açarken veya Notlara müzik koyarken ASLA engelleme yapılmaz.
        if (isCreationOrCameraScreen(rootNode) || isNotesOrMusicScreen(rootNode)) {
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        val now = SystemClock.uptimeMillis()

        // awaitingOverlayExit kilidinde zaman aşımı kontrolü (asılı kalmayı kesin önler)
        if (awaitingOverlayExit && now - awaitingOverlayExitTimestamp > overlayExitTimeoutMs) {
            awaitingOverlayExit = false
        }

        // ---- 1. ALT BAR SEKMELERİ ----
        val reelsTab = NodeUtils.findBottomNavTab(
            rootNode,
            listOf("clips_tab", "tab_clips", "reels_tab", "tab_reels"),
            listOf("reels", "reel")
        )
        val feedTab = NodeUtils.findBottomNavTab(
            rootNode,
            listOf("feed_tab", "tab_feed", "home_tab", "tab_home", "navigation_bar_home"),
            listOf("ana sayfa", "home", "başlangıç")
        )
        val profileTab = NodeUtils.findBottomNavTab(rootNode, listOf("profile_tab", "tab_profile"), listOf("profil", "profile"))
        val searchTab = NodeUtils.findBottomNavTab(rootNode, listOf("search_tab", "tab_search"), listOf("ara", "keşfet", "search", "explore"))

        val bottomBarVisible = reelsTab != null || feedTab != null || profileTab != null || searchTab != null
        val isReelsTabSelected = NodeUtils.isNodeSelected(reelsTab)
        val isFeedTabSelected = NodeUtils.isNodeSelected(feedTab)
        val searchTabSelected = NodeUtils.isNodeSelected(searchTab)
        val profileTabSelected = NodeUtils.isNodeSelected(profileTab)

        // =========================================================================
        // KURAL 3: ANA AKIŞ (FEED) KORUMASI
        // Alt bardaki "Ana Sayfa" (Home) sekmesi seçiliyken (isSelected == true)
        // ve alt gezinme çubuğu görünür durumdayken ekrandaki normal gönderi videolarını
        // kesinlikle engelleme.
        // =========================================================================
        if (bottomBarVisible && (isFeedTabSelected || isHomeFeedScreen(rootNode))) {
            activeSection = ActiveSection.HOME
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // =========================================================================
        // KURAL 1: KEŞFET (EXPLORE) SEKMESİ VE IZGARA ÖNİZLEMELERİ KORUMASI
        // Alt gezinme çubuğunda Keşfet (search_tab) sekmesi seçili iken ızgaradaki
        // küçük hareketli Reels önizlemelerini yoksay; ASLA engelleme tetikleme!
        // =========================================================================
        if (bottomBarVisible && searchTabSelected) {
            activeSection = ActiveSection.EXPLORE
            // Yalnızca kullanıcı bir videoya tıklayıp TAM EKRAN dikey oynatıcı açtığında
            // (alt bar gizlenip veya ekranın %85'inden fazlasını kapladığında) engelle
            val isFullScreenInExplore = isFullScreenClipsViewer(rootNode, event, bottomBarVisible = true)
            if (!isFullScreenInExplore) {
                awaitingOverlayExit = false
                singleReelGuard.reset()
                return DetectionResult.notDetected(platformName)
            }
        }

        // Profil Sayfası Koruması
        if (bottomBarVisible && (profileTabSelected || isOtherUserProfile(rootNode))) {
            activeSection = ActiveSection.PROFILE
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // Hikaye ve Paylaşım Ekranı Koruması
        if (isStoryViewer(rootNode) || isShareSheet(rootNode)) {
            awaitingOverlayExit = false
            return DetectionResult.notDetected(platformName)
        }

        // DM Sohbet Ekranı Koruması
        if (isDmChatConversation(rootNode)) {
            activeSection = ActiveSection.DM
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // =========================================================================
        // DURUM A – Alt Gezinme Çubuğu Ekranda Görünüyorsa (YALNIZCA Reels Sekmesi):
        // Alt navigasyon barı ekrandayken ASLA GLOBAL_ACTION_BACK (preferTabSwitch = false)
        // ÇAĞIRMA! Home sekmesine tıklama aksiyonunu YALNIZCA VE YALNIZCA alt bardaki
        // Reels sekmesi (clips_tab) isSelected == true iken çalıştır!
        // =========================================================================
        if (bottomBarVisible && isReelsTabSelected) {
            activeSection = ActiveSection.REELS
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.detected(
                platform = platformName,
                reason = "Instagram Reels sekmesi seçili -> Ana Sayfa Sekmesine Tıkla",
                preferTabSwitch = true,
                targetTabIds = listOf("feed_tab", "tab_feed", "home_tab", "tab_home", "navigation_bar_home"),
                targetHomeTabKeywords = listOf("ana sayfa", "home", "başlangıç")
            )
        }

        // Alt bar görünür durumdayken Reels sekmesi seçili değilse asla engelleme yapma
        if (bottomBarVisible) {
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // =========================================================================
        // DURUM B – Alt Gezinme Çubuğu Gizliyse (Ana Akıştan/Keşfet'ten Açılan Video):
        // Kullanıcı ana akıştaki bir videoya veya Keşfet'teki bir gönderiye tıkladığında
        // alt bar gizlenir ve tam ekran dikey oynatıcı (>%85 w ve h) açılır.
        // Ekrandaki hiçbir avatara/bağlantıya tıklama; yalnızca 1 kez GERİ bas.
        // =========================================================================
        val isFullScreenReelViewer = isFullScreenClipsViewer(rootNode, event, bottomBarVisible = false)
        val isPagerScroll = isVerticalPagerScrollEvent(event) && !commentBlocker.isCommentsSheetOpen(rootNode)

        val isActiveSessionScroll = singleReelGuard.isSessionActive &&
            activeSection == ActiveSection.DM &&
            isPagerScroll

        if (isFullScreenReelViewer || isActiveSessionScroll) {
            val hasDmQuickReply = !searchTabSelected &&
                NodeUtils.hasVisibleTextInRegion(
                    rootNode, 0.82f, 1f,
                    "mesaj gönder", "mesaj yaz", "send a message", "message..."
                )

            val openedFromDm = (activeSection == ActiveSection.DM || hasDmQuickReply) &&
                !searchTabSelected &&
                activeSection != ActiveSection.EXPLORE &&
                activeSection != ActiveSection.HOME

            // Ana Akıştan veya Keşfet'ten açılan tam ekran Reels oynatıcısı:
            // YALNIZCA 1 KEZ KONTROLLÜ GLOBAL_ACTION_BACK ile bir önceki ekrana dön
            if (!openedFromDm) {
                singleReelGuard.reset()

                if (awaitingOverlayExit) {
                    return DetectionResult.notDetected(platformName)
                }
                awaitingOverlayExit = true
                awaitingOverlayExitTimestamp = now
                return DetectionResult.detected(
                    platform = platformName,
                    reason = if (activeSection == ActiveSection.EXPLORE || searchTabSelected) {
                        "Instagram Keşfet Reel (Alt bar gizli) -> Geri ile Keşfet ızgarasına dön"
                    } else {
                        "Instagram Ana Akış tam ekran Reel (Alt bar gizli) -> Geri ile akışa dön"
                    },
                    preferTabSwitch = false
                )
            }

            // DM sohbetinden açılan Reels videosu
            activeSection = ActiveSection.DM
            val isDmReelAllowed = preferences.isInstagramDmReelsAllowedSync()

            if (!isDmReelAllowed) {
                singleReelGuard.reset()
                if (awaitingOverlayExit) {
                    return DetectionResult.notDetected(platformName)
                }
                awaitingOverlayExit = true
                awaitingOverlayExitTimestamp = now
                return DetectionResult.detected(
                    platform = platformName,
                    reason = "Instagram DM tam ekran Reel -> Geri",
                    preferTabSwitch = false
                )
            }

            // DM İzni (Tek Video) AÇIK: İlk videoya izin ver, kaydırınca 1 kez GERİ bas
            if (isPagerScroll) {
                val verdict = singleReelGuard.onPagerScrolled(now)
                if (verdict == InstagramSingleReelGuard.Verdict.BLOCK) {
                    if (awaitingOverlayExit) {
                        return DetectionResult.notDetected(platformName)
                    }
                    awaitingOverlayExit = true
                    awaitingOverlayExitTimestamp = now
                    return DetectionResult.detected(
                        platform = platformName,
                        reason = "Instagram DM Reels kaydırma engellendi (tek video sınırı)",
                        preferTabSwitch = false
                    )
                }
                return DetectionResult.notDetected(platformName)
            }

            val fingerprint = extractVideoFingerprint(rootNode)
            val verdict = singleReelGuard.onViewerVisible(now, fingerprint)
            if (verdict == InstagramSingleReelGuard.Verdict.BLOCK) {
                if (awaitingOverlayExit) {
                    return DetectionResult.notDetected(platformName)
                }
                awaitingOverlayExit = true
                awaitingOverlayExitTimestamp = now
                return DetectionResult.detected(
                    platform = platformName,
                    reason = "Instagram DM sonraki videoya geçiş engellendi",
                    preferTabSwitch = false
                )
            }

            return DetectionResult.notDetected(platformName)
        }

        // ---- 3. TAM EKRAN OYNATICI YOK İKEN: ALT BAR VE NORMAL SAYFA KONTROLLERİ ----

        // Alt bardaki Reels sekmesi seçiliyse (tam ekran render olmasa bile sekme seçildiği an)
        if (isReelsTabSelected) {
            activeSection = ActiveSection.REELS
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.detected(
                platform = platformName,
                reason = "Instagram Reels sekmesi -> Ana Sayfa",
                preferTabSwitch = true,
                targetTabIds = listOf("feed_tab"),
                targetHomeTabKeywords = listOf("ana sayfa", "home")
            )
        }

        // =========================================================================
        // KURAL: ANA AKIŞ (FEED) SERBESTTİR (Normal Kaydırma)
        // Kullanıcı ana sayfada gönderiler arasında yukarı/aşağı kaydırırken
        // (ekranda üst bar ve birden fazla gönderi/yorum satırı görünürken) MÜDAHALE ETME!
        // =========================================================================
        if (isFeedTabSelected || isHomeFeedScreen(rootNode)) {
            activeSection = ActiveSection.HOME
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // Profil Sayfası
        if (NodeUtils.isNodeSelected(profileTab) || isOtherUserProfile(rootNode)) {
            activeSection = ActiveSection.PROFILE
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // Keşfet Izgarası ve Arama
        if (searchTabSelected) {
            activeSection = ActiveSection.EXPLORE
            if (isExploreGridOrSearchScreen(rootNode)) {
                awaitingOverlayExit = false
                singleReelGuard.reset()
                return DetectionResult.notDetected(platformName)
            }
        }

        // Hikaye ve Paylaşım Ekranı
        if (isStoryViewer(rootNode) || isShareSheet(rootNode)) {
            awaitingOverlayExit = false
            return DetectionResult.notDetected(platformName)
        }

        // DM Sohbet Ekranı
        if (isDmChatConversation(rootNode)) {
            activeSection = ActiveSection.DM
            awaitingOverlayExit = false
            singleReelGuard.reset()
            return DetectionResult.notDetected(platformName)
        }

        // Akış kaydırmasında alt bar geçici gizlendiyse engelleme yapma
        if (activeSection == ActiveSection.HOME || activeSection == ActiveSection.PROFILE) {
            val hasDmQuickReplyOnScreen = NodeUtils.hasVisibleTextInRegion(
                rootNode, 0.82f, 1f,
                "mesaj gönder", "mesaj yaz", "send a message", "message..."
            )
            if (!hasDmQuickReplyOnScreen) {
                singleReelGuard.reset()
                return DetectionResult.notDetected(platformName)
            }
        }

        // Tam ekran oynatıcı kapandıysa kilidi sıfırla
        awaitingOverlayExit = false
        singleReelGuard.onViewerGone(now)
        return DetectionResult.notDetected(platformName)
    }

    private fun isFullScreenClipsViewer(
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent?,
        bottomBarVisible: Boolean
    ): Boolean {
        // Kesin güvenli ekranlar: İçerik üretme (kamera/Reels ekle), Notlar/Müzik arama
        if (isCreationOrCameraScreen(rootNode) || isNotesOrMusicScreen(rootNode)) {
            return false
        }

        val winH = NodeUtils.windowHeight(rootNode)
        val winW = run {
            val r = Rect()
            rootNode.getBoundsInScreen(r)
            r.width()
        }
        if (winH <= 0 || winW <= 0) return false

        // 1. Sağ kenar Reels aksiyonları (Beğen, Yorum, Paylaş sütunu) -> Kesin tam ekran Reels oynatıcısı
        if (hasRightSideReelActions(rootNode)) return true

        // 2. Tam ekran dikey Reels oynatıcı (clips_viewer_view_pager vb.)
        // DİKKAT: Keşfet ızgarasındaki küçük 3'lü önizlemeleri yoksay!
        // Yalnızca ekran genişliği ve yüksekliğinin %85'inden fazlasını kaplayan oynatıcıyı tanı!
        val fullScreenPagerIds = arrayOf(
            "clips_viewer_view_pager",
            "clips_viewer_fragment",
            "reel_viewer_view_pager",
            "clips_unified_video_container",
            "clips_viewer_root",
            "ig_clip_viewer",
            "clips_video_container"
        )
        val rect = Rect()
        val hasFullScreenPager = NodeUtils.anyNodeMatches(rootNode) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            val viewId = node.viewIdResourceName ?: return@anyNodeMatches false
            val matches = fullScreenPagerIds.any { viewId.contains(it, ignoreCase = true) }
            if (matches) {
                node.getBoundsInScreen(rect)
                rect.width() >= winW * 0.85f && rect.height() >= winH * 0.85f
            } else false
        }
        if (hasFullScreenPager) return true

        val className = event?.className?.toString() ?: ""
        if (className.contains("ClipsViewer", ignoreCase = true) ||
            className.contains("ReelViewer", ignoreCase = true)
        ) {
            return true
        }

        // Ekranın en üstünde veya aksiyonlarında Reels ibaresi ve video oynatıcı
        if (hasExactTopTitle(rootNode, "Reels") && NodeUtils.hasVisibleViewId(rootNode, "like_button", "comment_button")) {
            return true
        }

        return false
    }

    /**
     * Kamera, Reels Oluşturma ("Reels Ekle"), Hikaye veya Gönderi Hazırlama Ekranı Kalkanı.
     * Kullanıcı yeni bir Reel veya içerik üretirken ASLA engellenmez.
     */
    private fun isCreationOrCameraScreen(rootNode: AccessibilityNodeInfo): Boolean {
        // 1. Kamera, Reels oluşturma ve medya seçici view ID'leri
        if (NodeUtils.hasVisibleViewId(
                rootNode,
                "quick_capture_fragment",
                "quick_capture_container",
                "camera_view",
                "cam_view",
                "capture_controls",
                "camera_shutter_button",
                "media_picker",
                "gallery_grid",
                "gallery_folder_menu",
                "clips_creation",
                "clips_editor",
                "creation_main",
                "filter_view",
                "publish_screen",
                "caption_edit_text",
                "draft_saved",
                "video_trim_view",
                "clips_trim_layout",
                "post_capture_controls",
                "creation_secondary_actions",
                "direct_story_viewer"
            )
        ) {
            return true
        }

        // 2. Kamera ve Reels oluşturma metinleri
        if (NodeUtils.hasVisibleTextInRegion(
                rootNode, 0f, 1f,
                "reels oluştur", "reel oluştur", "create reel", "yeni reels", "yeni gönderi",
                "deklanşör", "taslak olarak kaydet", "taslaklar", "açıklama yaz",
                "kişileri etiketle", "zamanlayıcı", "metin ekle", "klip düzenle"
            )
        ) {
            return true
        }

        // 3. Kamera alt mod seçici barı (GÖNDERİ, HİKAYE, REELS, CANLI)
        val hasCameraModeSelector = NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.75f, 1f,
            "canlı", "live"
        ) && (
            NodeUtils.hasVisibleTextInRegion(rootNode, 0.75f, 1f, "hikaye", "story") ||
            NodeUtils.hasVisibleTextInRegion(rootNode, 0.75f, 1f, "gönderi", "post")
        )
        if (hasCameraModeSelector) {
            return true
        }

        // 4. Sağ/sol üstteki "İleri", "Paylaş", "Kapat" butonları
        val hasCreationActionBar = NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.16f,
            "yeni reels", "yeni gönderi", "taslaklar"
        )
        if (hasCreationActionBar) {
            return true
        }

        return false
    }

    /**
     * Instagram Notlar veya Müzik Seçme Ekranı Kalkanı.
     * Notlara müzik koyarken veya şarkı ararken ASLA engellenmez.
     */
    private fun isNotesOrMusicScreen(rootNode: AccessibilityNodeInfo): Boolean {
        // 1. Notlar veya Müzik Arama view ID'leri
        if (NodeUtils.hasVisibleViewId(
                rootNode,
                "music_search",
                "music_browse",
                "audio_page",
                "music_player",
                "notes_composer",
                "notes_bubble",
                "note_text",
                "audio_search",
                "music_row_container",
                "track_list",
                "audio_list",
                "search_music_box"
            )
        ) {
            return true
        }

        // 2. Not oluşturma veya Müzik arama metinleri
        if (NodeUtils.hasVisibleTextInRegion(
                rootNode, 0f, 1f,
                "müzik ara", "search music", "şarkı ara", "search songs",
                "not bırak", "leave a note", "notunu paylaş", "share a note",
                "düşüncelerini paylaş", "share what's on your mind", "notlar",
                "önizlemeyi çal", "play preview", "önizlemeyi durdur", "stop preview",
                "ses parçaları", "şarkılar"
            )
        ) {
            return true
        }

        return false
    }

    private fun isHomeFeedScreen(rootNode: AccessibilityNodeInfo): Boolean {
        if (isFullScreenClipsViewer(rootNode, null, false)) return false
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "reel_tray",
            "MainFeedFragment",
            "feed_timeline"
        ) || NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.22f,
            "hikayen", "your story", "senin için", "for you"
        )
    }

    private fun isExploreGridOrSearchScreen(rootNode: AccessibilityNodeInfo): Boolean {
        if (isFullScreenClipsViewer(rootNode, null, false)) return false
        if (hasRightSideReelActions(rootNode)) return false
        if (NodeUtils.hasVisibleViewId(
                rootNode,
                "clips_viewer_view_pager",
                "reel_viewer_recycler_view",
                "clips_viewer_fragment",
                "reel_viewer_view_pager"
            )
        ) return false

        if (NodeUtils.hasVisibleViewId(
                rootNode,
                "action_bar_search_edit_text",
                "search_row"
            )
        ) {
            return true
        }

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = winRect.height()
        if (w <= 0 || h <= 0) return false

        val rect = Rect()
        return NodeUtils.anyNodeMatches(rootNode) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            val t = node.text?.toString()?.trim()?.lowercase() ?: ""
            val d = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""
            if (t != "ara" && t != "search" && d != "ara" && d != "search") {
                return@anyNodeMatches false
            }
            node.getBoundsInScreen(rect)
            rect.width() > 0 && rect.height() > 0 &&
                rect.exactCenterY() in (h * 0.02f)..(h * 0.16f) &&
                (rect.width() >= w * 0.30f || rect.exactCenterX() <= w * 0.65f)
        }
    }

    private fun isStoryViewer(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "reel_viewer_media_container",
            "story_viewer"
        ) || NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.80f, 1f,
            "hikayeye yanıt", "reply to story"
        )
    }

    private fun isOtherUserProfile(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.08f, 0.55f,
            "takipçi", "followers"
        ) && NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.08f, 0.55f,
            "gönderi", "posts", "takip", "following"
        )
    }

    private fun isShareSheet(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "direct_share_sheet",
            "share_sheet"
        )
    }

    private fun hasRightSideReelActions(rootNode: AccessibilityNodeInfo): Boolean {
        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = winRect.height()
        if (w <= 0 || h <= 0) return false

        var likeX: Float? = null
        var likeY: Float? = null
        var commentX: Float? = null
        var commentY: Float? = null
        var shareOrAudioFound = false
        val rect = Rect()

        NodeUtils.findNode(rootNode) { node ->
            if (node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                val cx = rect.exactCenterX()
                val cy = rect.exactCenterY()
                val isCompactRightEdgeIcon = rect.width() in 1..(w * 0.28f).toInt() &&
                    rect.height() in 1..(h * 0.16f).toInt() &&
                    rect.left >= w * 0.68f &&
                    cx >= w * 0.72f &&
                    cy in (h * 0.28f)..(h * 0.88f)

                if (isCompactRightEdgeIcon) {
                    val text = node.text?.toString()?.lowercase() ?: ""
                    val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                    val combined = "$text $desc"

                    if (likeY == null && (
                            combined.contains("beğen") || combined.contains("like")
                        )
                    ) {
                        likeX = cx
                        likeY = cy
                    }
                    if (commentY == null && (
                            combined.contains("yorum") || combined.contains("comment")
                        )
                    ) {
                        commentX = cx
                        commentY = cy
                    }
                    if (combined.contains("paylaş") || combined.contains("share") ||
                        combined.contains("gönder") || combined.contains("send") ||
                        combined.contains("yeniden paylaş") || combined.contains("repost") ||
                        combined.contains("orijinal ses") || combined.contains("original audio")
                    ) {
                        shareOrAudioFound = true
                    }
                }
            }
            false
        }

        val lX = likeX ?: return false
        val lY = likeY ?: return false
        val cX = commentX ?: return false
        val cY = commentY ?: return false

        val sameVerticalColumn = abs(lX - cX) <= w * 0.12f
        val commentBelowLike = (cY - lY) in (h * 0.035f)..(h * 0.28f)

        return sameVerticalColumn && commentBelowLike
    }

    private fun hasExactTopTitle(rootNode: AccessibilityNodeInfo, title: String): Boolean {
        val h = NodeUtils.windowHeight(rootNode)
        if (h <= 0) return false
        val rect = Rect()
        return NodeUtils.anyNodeMatches(rootNode) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            val t = node.text?.toString()?.trim() ?: ""
            val d = node.contentDescription?.toString()?.trim() ?: ""
            if (!t.equals(title, ignoreCase = true) && !d.equals(title, ignoreCase = true)) {
                return@anyNodeMatches false
            }
            node.getBoundsInScreen(rect)
            rect.width() > 0 && rect.height() > 0 && rect.exactCenterY() in (h * 0.02f)..(h * 0.16f)
        }
    }

    private fun hasDmCallHeader(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.18f,
            "sesli arama", "görüntülü arama", "audio call", "video call", "sesli ara", "görüntülü ara"
        ) || NodeUtils.hasVisibleViewId(
            rootNode,
            "header_call_button", "header_video_call_button", "direct_thread_header"
        )
    }

    private fun isDmChatConversation(rootNode: AccessibilityNodeInfo): Boolean {
        if (hasDmCallHeader(rootNode)) return true
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "row_thread_composer",
            "direct_thread",
            "thread_title",
            "direct_inbox",
            "inbox_refreshable_thread_list_recyclerview"
        ) || NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.82f, 1f,
            "sesli mesaj", "voice message", "çıkartma", "sticker", "mesaj...", "message..."
        ) || NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.25f,
            "mesajlar", "messages", "sohbetler", "chats", "istekler", "requests"
        )
    }

    private fun isVerticalPagerScrollEvent(event: AccessibilityEvent?): Boolean {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return false
        val cls = event.className?.toString() ?: ""

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val dx = abs(event.scrollDeltaX)
            val dy = abs(event.scrollDeltaY)
            if (dx > dy && dx > 0) return false
        }

        if (cls.contains("ViewPager", ignoreCase = true)) {
            return true
        }

        if (cls.contains("RecyclerView", ignoreCase = true)) {
            if (event.itemCount >= 2 && event.fromIndex in 0..1 && event.toIndex in 1..2 && event.toIndex > event.fromIndex) {
                return true
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P && abs(event.scrollDeltaY) > 140) {
                return true
            }
        }
        return false
    }

    private fun extractVideoFingerprint(rootNode: AccessibilityNodeInfo?): String? {
        if (rootNode == null) return null

        val authorById = NodeUtils.findNode(rootNode) { node ->
            node.isVisibleToUser && (
                node.viewIdResourceName?.endsWith(":id/row_feed_photo_profile_name") == true ||
                    node.viewIdResourceName?.contains("clips_author") == true ||
                    node.viewIdResourceName?.contains("user_name") == true
                ) && !node.text.isNullOrEmpty()
        }?.text?.toString()?.trim()

        if (!authorById.isNullOrEmpty()) return authorById

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = winRect.height()
        if (w <= 0 || h <= 0) return null

        val ignoredWords = setOf(
            "takip", "follow", "takipet", "following", "reels", "beğen", "like",
            "yorum", "comment", "paylaş", "share", "daha", "more", "ses", "audio",
            "orijinal", "original", "mesaj", "message", "gönder", "send", "sponsorlu", "sponsored"
        )
        val rect = Rect()
        val handleNode = NodeUtils.findNode(rootNode) { node ->
            if (!node.isVisibleToUser) return@findNode false
            val txt = node.text?.toString()?.trim() ?: return@findNode false
            if (txt.length !in 3..30 || txt.contains(" ")) return@findNode false
            val clean = txt.removePrefix("@")
            val isUsernameShape = clean.all { it.isLetterOrDigit() || it == '_' || it == '.' } &&
                clean.any { it.isLetter() }
            if (!isUsernameShape) return@findNode false
            if (ignoredWords.contains(clean.lowercase())) return@findNode false

            node.getBoundsInScreen(rect)
            rect.width() > 0 && rect.height() > 0 &&
                rect.exactCenterX() <= w * 0.62f &&
                rect.exactCenterY() in (h * 0.58f)..(h * 0.90f)
        }

        return handleNode?.text?.toString()?.trim()
    }
}

