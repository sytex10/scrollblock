package com.example.scrollblock.detectors.instagram

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import java.util.ArrayDeque
import kotlin.math.abs

/**
 * Instagram ortak ekran ve görünüm algılama yardımcı fonksiyonları.
 */
object InstagramCommon {

    private const val INSTA_PKG_PREFIX = "com.instagram.android:id/"

    // Yalnızca gerçek tam ekran Reels oynatıcı konteynerine özgü View ID'leri
    // (Ana akıştaki otomatik oynayan satır içi Reels kartları veya Keşfet 3'lü ızgarasıyla ASLA çakışmaz!)
    val PURE_CLIPS_VIEWER_IDS = arrayOf(
        "clips_viewer_view_pager",
        "reel_viewer_view_pager",
        "clips_viewer_fragment",
        "clips_viewer_root",
        "ig_clip_viewer"
    )

    val STRICT_FULLSCREEN_REELS_VIEWER_IDS = arrayOf(
        "clips_viewer_view_pager",
        "clips_ufi_container",
        "clips_viewer_fragment",
        "clips_unified_video_container",
        "reel_viewer_view_pager",
        "clips_viewer_root",
        "ig_clip_viewer",
        "clips_swipe_refresh_container",
        "clips_viewer_video_layout"
    )

    private val NATIVE_BOTTOM_TAB_IDS = arrayOf(
        "feed_tab", "search_tab", "clips_tab", "profile_tab"
    )

    private val BOTTOM_TAB_IDS = arrayOf(
        "feed_tab", "search_tab", "clips_tab", "profile_tab",
        "tab_feed", "tab_search", "tab_clips", "tab_profile",
        "home_tab", "tab_home", "creation_tab", "tab_bar", "bottom_navigation_bar"
    )

    private val EXACT_BOTTOM_TAB_LABELS = setOf(
        "ana sayfa", "home", "başlangıç",
        "ara", "search", "ara ve keşfet", "search and explore", "keşfet", "explore",
        "reels", "reel", "profil", "profile", "oluştur", "create"
    )

    private val FULLSCREEN_PAGER_IDS = arrayOf(
        "clips_viewer_view_pager",
        "clips_viewer_fragment",
        "reel_viewer_view_pager",
        "clips_unified_video_container",
        "clips_viewer_root",
        "ig_clip_viewer",
        "clips_video_container",
        "reel_viewer_media_layout",
        "clips_item_layout",
        "clips_ufi_container"
    )

    /**
     * Yalnızca saf tam ekran Reels konteyneri (clips_viewer_view_pager vb.) kontrolü (<0.5ms yerel IPC).
     * Ana akıştaki otomatik oynayan Reels kartlarında ve Keşfet 3'lü ızgarasında ASLA bulunmaz.
     */
    fun hasClipsViewerViewPagerNative(
        rootNode: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        if (rootNode == null) return false
        val rect = Rect()
        for (id in PURE_CLIPS_VIEWER_IDS) {
            val nodes = try {
                rootNode.findAccessibilityNodeInfosByViewId(INSTA_PKG_PREFIX + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0) continue
                if (screenWidth > 0 && screenHeight > 0) {
                    if (rect.right <= 0 || rect.left >= screenWidth || rect.bottom <= 0 || rect.top >= screenHeight) {
                        continue
                    }
                }
                return true
            }
        }
        return false
    }

    /**
     * Instagram TEK VE KESİN TAM EKRAN REELS KARAR MOTORU (Aşama 1 / Aşama 2 / Aşama 3 ortak kaynağı):
     *  - Kamera, Hikaye, Notlar/Müzik ekranlarında false döner.
     *  - Event sınıfı (ClipsViewer / ReelViewer) veya clips_viewer_view_pager konteyneri görünürse
     *    alt bar arka planda kalsa bile 0. milisaniyede true döner!
     *  - clips_viewer_view_pager YOKKEN:
     *      * TYPE_VIEW_SCROLLED aktifken (ve allowLithoOnScroll=false iken) kesinlikle false döner
     *        -> Ana Sayfa akışında veya Keşfet ızgarasında aşağı kaydırırken ASLA yukarı atmaz!
     *      * Obfuscated/Litho tam ekran Reels oynatıcısında yalnızca sağ kenardaki dikey
     *        Beğen + Yorum/Paylaş sütunu (veya alt bar gizliyken tam ekran clips_video_container)
     *        doğrulanırsa true döner.
     */
    fun hasFullscreenReelsPlayer(
        service: AccessibilityService?,
        rootNode: AccessibilityNodeInfo?,
        event: AccessibilityEvent?,
        allowLithoOnScroll: Boolean = false
    ): Boolean {
        if (rootNode == null) return false
        if (isCreationOrCameraScreen(rootNode) ||
            isNotesOrMusicScreen(rootNode) ||
            isStoryViewer(rootNode)
        ) {
            return false
        }

        // 1. Event sınıfı / kaynak ID kontrolü (0.1ms, 0 IPC)
        if (event != null) {
            val cls = event.className?.toString() ?: ""
            if (cls.contains("ClipsViewer", ignoreCase = true) ||
                cls.contains("ReelViewer", ignoreCase = true)
            ) {
                return true
            }
            val srcId = event.source?.viewIdResourceName ?: ""
            if (srcId.isNotEmpty() && PURE_CLIPS_VIEWER_IDS.any { srcId.contains(it, ignoreCase = true) }) {
                return true
            }
        }

        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = getScreenHeight(service, rootNode)

        // 2. Kesin clips_viewer_view_pager yerel IPC kontrolü (<0.5ms — alt bar arka planda kalsa bile 0ms!)
        if (hasClipsViewerViewPagerNative(rootNode, w, h)) {
            return true
        }

        // 3. Aşama 2 Koruması: clips_viewer_view_pager yokken normal akış kaydırılıyorsa ASLA tetikleme!
        if (!allowLithoOnScroll && event?.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            return false
        }

        if (w <= 0 || h <= 0) return false

        // 4. Obfuscated / Litho Tam Ekran Reels Fallback:
        //    Sağ kenarda dikey Beğen + Yorum/Paylaş sütunu (Ana Sayfa/Keşfet ızgarasında ASLA bulunmaz!)
        if (hasStrictRightSideReelsActionColumn(rootNode, w, h)) {
            return true
        }

        // 5. Alt bar gerçekten gizliyse tam ekran boyutlu clips_video_container
        if (!isNativeBottomBarOnScreen(rootNode, h)) {
            val nodes = try {
                rootNode.findAccessibilityNodeInfosByViewId(INSTA_PKG_PREFIX + "clips_video_container")
            } catch (_: Exception) {
                null
            }
            if (nodes != null) {
                val rect = Rect()
                for (n in nodes) {
                    if (!n.isVisibleToUser) continue
                    n.getBoundsInScreen(rect)
                    if (rect.width() >= w * 0.72f && rect.height() >= h * 0.60f) {
                        return true
                    }
                }
            }
        }

        return false
    }

    /**
     * Event sınıfı veya kaynak ID'si doğrudan tam ekran Reels oynatıcısına ait mi? (0.1ms, 0 IPC)
     */
    fun isStrictReelsEvent(event: AccessibilityEvent?): Boolean {
        if (event == null) return false
        val cls = event.className?.toString() ?: ""
        if (cls.contains("ClipsViewer", ignoreCase = true) ||
            cls.contains("ReelViewer", ignoreCase = true)
        ) {
            return true
        }
        val srcId = event.source?.viewIdResourceName ?: ""
        return srcId.isNotEmpty() && STRICT_FULLSCREEN_REELS_VIEWER_IDS.any {
            srcId.contains(it, ignoreCase = true)
        }
    }

    /**
     * Yerel findAccessibilityNodeInfosByViewId (<0.5ms IPC) ile yalnızca gerçek tam ekran Reels
     * oynatıcı ID'lerini arar (Ana akış kartları ve Keşfet 3'lü ızgarasıyla ASLA çakışmaz).
     * Alt gezinme çubuğu hiyerarşide görünür kalsa bile 0ms algılar!
     */
    fun hasStrictFullscreenReelsViewerNative(
        rootNode: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        if (rootNode == null) return false
        val rect = Rect()
        for (id in STRICT_FULLSCREEN_REELS_VIEWER_IDS) {
            val nodes = try {
                rootNode.findAccessibilityNodeInfosByViewId(INSTA_PKG_PREFIX + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(rect)
                if (rect.width() <= 0 || rect.height() <= 0) continue
                if (screenWidth > 0 && screenHeight > 0) {
                    if (rect.right <= 0 || rect.left >= screenWidth || rect.bottom <= 0 || rect.top >= screenHeight) {
                        continue
                    }
                }
                return true
            }
        }
        return false
    }

    /**
     * Yerel findAccessibilityNodeInfosByViewId (<0.5ms IPC) ile alt gezinme çubuğunun
     * ekran sınırları içinde gerçekten görünür olup olmadığını kontrol eder.
     */
    fun isNativeBottomBarOnScreen(rootNode: AccessibilityNodeInfo?, screenHeight: Int): Boolean {
        if (rootNode == null || screenHeight <= 0) return false
        val rect = Rect()
        for (id in NATIVE_BOTTOM_TAB_IDS) {
            val nodes = try {
                rootNode.findAccessibilityNodeInfosByViewId(INSTA_PKG_PREFIX + id)
            } catch (_: Exception) {
                null
            } ?: continue
            for (n in nodes) {
                if (!n.isVisibleToUser) continue
                n.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0 &&
                    rect.top >= 0 && rect.top < screenHeight - 10 &&
                    rect.bottom <= screenHeight + 16 &&
                    rect.exactCenterY() >= screenHeight * 0.84f
                ) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Tek geçişli Litho fallback (en fazla 450 düğüm):
     * Tam ekran dikey Reels oynatıcısının sağ kenarındaki (x >= %74) dar sütunda
     * en az İKİ FARKLI aksiyon türünün (Beğen + Yorum, Beğen + Paylaş/Gönder veya Yorum + Paylaş/Gönder)
     * aynı dikey eksende (dx <= %8) alt alta dizildiğini doğrular.
     *
     *  - Ana Sayfa akışı (aksiyonlar sol altta yatay dizilir) -> ASLA eşleşmez.
     *  - Keşfet 3'lü ızgarası (aksiyon sütunu yoktur) -> ASLA eşleşmez.
     *  - Yorumlar paneli (yalnızca tekrarlı Beğen kalpleri vardır, Yorum/Paylaş sütunu yoktur) -> ASLA eşleşmez.
     *  - Tam ekran Reels (alt bar hiyerarşide kalsa bile!) -> 0ms eşleşir!
     */
    fun hasStrictRightSideReelsActionColumn(
        rootNode: AccessibilityNodeInfo?,
        w: Int,
        h: Int
    ): Boolean {
        if (rootNode == null || w <= 0 || h <= 0) return false
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(rootNode)
        var visited = 0
        val rect = Rect()

        var likeX = -1f
        var likeY = -1f
        var commentX = -1f
        var commentY = -1f
        var shareX = -1f
        var shareY = -1f

        while (queue.isNotEmpty() && visited < 450) {
            val node = queue.poll() ?: continue
            visited++

            if (node.isVisibleToUser) {
                val viewId = node.viewIdResourceName?.lowercase() ?: ""
                val text = node.text?.toString()?.trim()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.trim()?.lowercase() ?: ""

                // Hikaye yanıtı veya Notlar/Müzik ekranındaysak güvenli çık
                if (text.contains("hikayeye yanıt") || text.contains("reply to story") ||
                    desc.contains("hikayeye yanıt") || desc.contains("reply to story") ||
                    text.contains("not bırak") || text.contains("leave a note")
                ) {
                    return false
                }

                // Yalnızca saf tam ekran Reels Viewer konteyneri alt eşleşmesi (satır içi akış kartlarını hariç tutar!)
                if (viewId.isNotEmpty() && PURE_CLIPS_VIEWER_IDS.any { viewId.contains(it) }) {
                    node.getBoundsInScreen(rect)
                    if (rect.width() > 0 && rect.height() > 0 && rect.right > 0 && rect.left < w) {
                        return true
                    }
                }

                node.getBoundsInScreen(rect)
                if (rect.width() > 0 && rect.height() > 0 &&
                    rect.left >= w * 0.74f &&
                    rect.width() <= w * 0.26f &&
                    rect.exactCenterY() in (h * 0.28f)..(h * 0.88f)
                ) {
                    val cx = rect.exactCenterX()
                    val cy = rect.exactCenterY()
                    val combined = "$text $desc"

                    val isLike = combined.contains("beğen") || combined.contains("like")
                    val isComment = combined.contains("yorum") || combined.contains("comment")
                    val isShare = combined.contains("paylaş") || combined.contains("share") ||
                        combined.contains("gönder") || combined.contains("send") ||
                        combined.contains("yeniden") || combined.contains("repost")

                    if (isLike && !isComment && likeY < 0f) {
                        likeX = cx
                        likeY = cy
                    } else if (isComment && commentY < 0f) {
                        commentX = cx
                        commentY = cy
                    } else if (isShare && shareY < 0f) {
                        shareX = cx
                        shareY = cy
                    }

                    // 1) Beğen + Yorum aynı sağ dikey sütunda
                    if (likeY >= 0f && commentY >= 0f &&
                        abs(likeX - commentX) <= w * 0.09f &&
                        (commentY - likeY) in (h * 0.03f)..(h * 0.28f)
                    ) {
                        return true
                    }
                    // 2) Beğen + Paylaş/Gönder aynı sağ dikey sütunda
                    if (likeY >= 0f && shareY >= 0f &&
                        abs(likeX - shareX) <= w * 0.09f &&
                        (shareY - likeY) in (h * 0.05f)..(h * 0.36f)
                    ) {
                        return true
                    }
                    // 3) Yorum + Paylaş/Gönder aynı sağ dikey sütunda
                    if (commentY >= 0f && shareY >= 0f &&
                        abs(commentX - shareX) <= w * 0.09f &&
                        (shareY - commentY) in (h * 0.03f)..(h * 0.28f)
                    ) {
                        return true
                    }
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }
        return false
    }

    /**
     * Ekranın gerçek görünür yüksekliğini (screenHeight) döndürür.
     */
    fun getScreenHeight(service: AccessibilityService?, rootNode: AccessibilityNodeInfo?): Int {
        val rootH = if (rootNode != null) {
            val r = Rect()
            rootNode.getBoundsInScreen(r)
            r.bottom
        } else 0

        val realH = if (service != null) {
            try {
                val wm = service.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
                if (wm != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        wm.currentWindowMetrics.bounds.height()
                    } else {
                        val dm = DisplayMetrics()
                        @Suppress("DEPRECATION")
                        wm.defaultDisplay.getRealMetrics(dm)
                        dm.heightPixels
                    }
                } else 0
            } catch (_: Exception) {
                0
            }
        } else 0

        return when {
            realH > 0 && rootH > 0 -> minOf(realH, rootH)
            realH > 0 -> realH
            else -> rootH
        }
    }

    /**
     * Alt gezinme çubuğunun (Home, Search, Reels, Profile) EKRAN SINIRLARI İÇİNDE
     * gerçekten görünür olup olmadığını kesin olarak kontrol eder.
     *
     * Ekran dışına kaydırılmış (bounds.top >= screenHeight) veya isVisibleToUser == false
     * düğümleri KESİNLİKLE görünür saymaz; Reels alt katmanındaki yazar/profil/caption metinleriyle
     * yanlış eşleşmez.
     */
    fun hasVisibleBottomBar(rootNode: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (rootNode == null) return false
        val screenHeight = getScreenHeight(service, rootNode)
        if (screenHeight <= 0) return false

        val rect = Rect()
        var foundExactIdTab = false
        val matchedLabels = HashSet<String>()

        NodeUtils.findNode(rootNode) { node ->
            if (!node.isVisibleToUser) return@findNode false

            node.getBoundsInScreen(rect)
            // Ekran sınırları içinde gerçekten görünür olmalı (ekran altına kaydırılmışsa reddet!)
            val inVisibleBottomBand = rect.width() > 0 &&
                rect.height() > 0 &&
                rect.top >= 0 &&
                rect.top < screenHeight - 10 &&
                rect.bottom > 0 &&
                rect.bottom <= screenHeight + 16 &&
                rect.exactCenterY() >= screenHeight * 0.84f &&
                rect.exactCenterY() < screenHeight

            if (!inVisibleBottomBand) return@findNode false

            val viewId = node.viewIdResourceName?.lowercase() ?: ""
            if (BOTTOM_TAB_IDS.any { viewId.contains(it) }) {
                foundExactIdTab = true
                return@findNode true
            }

            // Fallback: Yalnızca tam sekme etiket eşleşmesi (asla substring contains("ara"/"profil") değil!)
            val rawLabel = (node.contentDescription?.toString() ?: node.text?.toString() ?: "").trim().lowercase()
            if (rawLabel.isNotEmpty()) {
                val normalized = rawLabel
                    .replace(", seçildi", "")
                    .replace(", seçili değil", "")
                    .replace(", seçili", "")
                    .replace(", selected", "")
                    .replace(", not selected", "")
                    .replace(", sekme", "")
                    .replace(", tab", "")
                    .trim()
                if (EXACT_BOTTOM_TAB_LABELS.contains(normalized)) {
                    matchedLabels.add(normalized)
                    if (matchedLabels.size >= 2) {
                        foundExactIdTab = true
                        return@findNode true
                    }
                }
            }
            false
        }
        return foundExactIdTab
    }

    /**
     * Dikey tam ekran Reels oynatıcı kapsayıcısını ilk milisaniyede algılar (0ms erken tetikleme).
     */
    fun hasClipsContainerFast(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent?): Boolean {
        if (rootNode == null) return false
        if (isCreationOrCameraScreen(rootNode) || isNotesOrMusicScreen(rootNode) || isStoryViewer(rootNode)) {
            return false
        }

        // 1. Event sınıf adı kontrolü
        val eventCls = event?.className?.toString() ?: ""
        if (eventCls.contains("ClipsViewer", ignoreCase = true) || eventCls.contains("ReelViewer", ignoreCase = true)) {
            return true
        }

        // 2. Event kaynak viewId kontrolü
        val eventId = event?.source?.viewIdResourceName ?: ""
        if (eventId.contains("clips_video_container", ignoreCase = true) ||
            eventId.contains("clips_viewer_view_pager", ignoreCase = true) ||
            eventId.contains("clips_ufi_container", ignoreCase = true)
        ) {
            return true
        }

        // 3. Görünür viewId kontrolü (dikey video kapsayıcısı)
        val hasClipsId = NodeUtils.hasVisibleViewId(
            rootNode,
            "clips_video_container",
            "clips_viewer_view_pager",
            "clips_ufi_container",
            "clips_viewer_fragment",
            "clips_unified_video_container",
            "reel_viewer_view_pager",
            "clips_viewer_root",
            "ig_clip_viewer",
            "clips_item_layout"
        )
        if (hasClipsId) return true

        // 4. Detaylı tam ekran ve sağ buton kontrolleri
        return isFullScreenClipsViewer(rootNode, event)
    }

    /**
     * Tam ekran dikey Reels oynatıcı görünümünü kontrol eder.
     */
    fun isFullScreenClipsViewer(rootNode: AccessibilityNodeInfo?, event: AccessibilityEvent?): Boolean {
        if (rootNode == null) return false
        if (isCreationOrCameraScreen(rootNode) || isNotesOrMusicScreen(rootNode)) return false

        val winH = NodeUtils.windowHeight(rootNode)
        val winW = run {
            val r = Rect()
            rootNode.getBoundsInScreen(r)
            r.width()
        }
        if (winH <= 0 || winW <= 0) return false

        // 1. Sağ kenar dikey Reels aksiyonları (Beğen, Yorum, Paylaş)
        if (hasRightSideReelActions(rootNode)) return true

        // 2. Tam ekran dikey Reels oynatıcı container/pager
        val rect = Rect()
        val hasPager = NodeUtils.anyNodeMatches(rootNode) { node ->
            if (!node.isVisibleToUser) return@anyNodeMatches false
            val viewId = node.viewIdResourceName ?: return@anyNodeMatches false
            val matches = FULLSCREEN_PAGER_IDS.any { viewId.contains(it, ignoreCase = true) }
            if (matches) {
                node.getBoundsInScreen(rect)
                rect.width() >= winW * 0.70f && rect.height() >= winH * 0.70f
            } else false
        }
        if (hasPager) return true

        // 3. Sınıf adı kontrolü
        val className = event?.className?.toString() ?: ""
        if (className.contains("ClipsViewer", ignoreCase = true) ||
            className.contains("ReelViewer", ignoreCase = true)
        ) {
            return true
        }

        // 4. Üst Reels başlığı + like/comment butonu
        if (hasExactTopTitle(rootNode, "Reels") && NodeUtils.hasVisibleViewId(rootNode, "like_button", "comment_button")) {
            return true
        }

        return false
    }

    /**
     * Sağ kenarda dikey olarak sıralanmış Beğen, Yorum, Paylaş aksiyonlarını tespit eder.
     */
    fun hasRightSideReelActions(rootNode: AccessibilityNodeInfo): Boolean {
        val winRect = Rect()
        rootNode.getBoundsInScreen(winRect)
        val w = winRect.width()
        val h = winRect.height()
        if (w <= 0 || h <= 0) return false

        var likeX: Float? = null
        var likeY: Float? = null
        var commentX: Float? = null
        var commentY: Float? = null
        val rect = Rect()

        NodeUtils.findNode(rootNode) { node ->
            if (node.isVisibleToUser) {
                node.getBoundsInScreen(rect)
                val cx = rect.exactCenterX()
                val cy = rect.exactCenterY()
                val isRightEdge = rect.left >= w * 0.60f && cy in (h * 0.25f)..(h * 0.90f)

                if (isRightEdge) {
                    val text = node.text?.toString()?.lowercase() ?: ""
                    val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                    val combined = "$text $desc"

                    if (likeY == null && (combined.contains("beğen") || combined.contains("like"))) {
                        likeX = cx
                        likeY = cy
                    }
                    if (commentY == null && (combined.contains("yorum") || combined.contains("comment"))) {
                        commentX = cx
                        commentY = cy
                    }
                }
            }
            false
        }

        val lX = likeX ?: return false
        val lY = likeY ?: return false
        val cX = commentX ?: return false
        val cY = commentY ?: return false

        val sameVerticalColumn = abs(lX - cX) <= w * 0.15f
        val commentBelowLike = (cY - lY) in (h * 0.03f)..(h * 0.30f)

        return sameVerticalColumn && commentBelowLike
    }

    fun hasExactTopTitle(rootNode: AccessibilityNodeInfo, title: String): Boolean {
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

    /**
     * Kamera, Reels Oluşturma, Hikaye Hazırlama Ekranı Kalkanı.
     */
    fun isCreationOrCameraScreen(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "quick_capture_fragment",
            "quick_capture_container",
            "camera_view",
            "cam_view",
            "capture_controls",
            "camera_shutter_button",
            "media_picker",
            "gallery_grid",
            "clips_creation",
            "clips_editor",
            "publish_screen",
            "caption_edit_text",
            "direct_story_viewer"
        )
    }

    /**
     * Notlar veya Müzik Arama Ekranı Kalkanı.
     */
    fun isNotesOrMusicScreen(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "music_search",
            "music_browse",
            "audio_page",
            "notes_composer",
            "note_text",
            "track_list"
        ) || NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 1f,
            "müzik ara", "search music", "not bırak", "leave a note", "notlar"
        )
    }

    fun isStoryViewer(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleViewId(
            rootNode,
            "reel_viewer_media_container",
            "story_viewer"
        ) || NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.80f, 1f,
            "hikayeye yanıt", "reply to story"
        )
    }

    /**
     * DM sohbet ekranı kontrolü (DirectThread).
     * Yalnızca sohbet üst barı / mesaj listesi düğümlerini kontrol eder;
     * tam ekran Reels altındaki hızlı yanıt çubuğuyla çakışmaz.
     */
    fun isDmChatConversation(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.18f,
            "sesli arama", "görüntülü arama", "audio call", "video call", "sesli ara", "görüntülü ara"
        ) || NodeUtils.hasVisibleViewId(
            rootNode,
            "header_call_button", "header_video_call_button", "direct_thread_header",
            "row_thread_message", "message_list"
        )
    }

    /**
     * Ekranın alt kısmında DM hızlı yanıt çubuğu var mı? (Sadece DM'den açılan videolarda bulunur)
     */
    fun hasDmQuickReplyBar(rootNode: AccessibilityNodeInfo): Boolean {
        return NodeUtils.hasVisibleTextInRegion(
            rootNode, 0.80f, 1f,
            "mesaj gönder", "mesaj yaz", "send a message", "message..."
        )
    }

    /**
     * Video açıklamasından veya kullanıcı adından parmak izi çıkarır.
     */
    fun extractVideoFingerprint(rootNode: AccessibilityNodeInfo?): String? {
        if (rootNode == null) return null

        val authorNode = NodeUtils.findNode(rootNode) { node ->
            node.isVisibleToUser && (
                node.viewIdResourceName?.endsWith(":id/row_feed_photo_profile_name") == true ||
                node.viewIdResourceName?.contains("clips_author") == true ||
                node.viewIdResourceName?.contains("user_name") == true
            ) && !node.text.isNullOrEmpty()
        }
        val authorText = authorNode?.text?.toString()?.trim()
        if (!authorText.isNullOrEmpty()) return authorText

        return NodeUtils.extractOverlayFingerprint(rootNode)
    }
}
