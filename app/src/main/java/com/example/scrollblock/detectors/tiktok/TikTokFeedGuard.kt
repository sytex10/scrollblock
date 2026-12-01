package com.example.scrollblock.detectors.tiktok

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.scrollblock.detector.NodeUtils
import com.example.scrollblock.detectors.instagram.InstagramCommon
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.service.ScrollBlockAccessibilityService

class TikTokFeedGuard(
    private val preferences: BlockPreferences
) {
    companion object {
        private const val TAG = "TikTokFeedGuard"
        private const val INBOX_RETRY_INTERVAL_MS = 250L
        private const val MAX_INBOX_RETRIES = 4
        private const val MAX_NULL_TAB_POLLS = 6
        private const val RETRY_SESSION_TIMEOUT_MS = 2_500L
        private const val POST_SESSION_COOLDOWN_MS = 1_200L
        private const val SINGLE_TAP_GESTURE_COOLDOWN_MS = 1_800L
        private const val USER_INTERACTION_QUIET_MS = 350L
        private const val CREATION_GRACE_MS = 300_000L

        @Volatile
        var creationGraceUntil: Long = 0L

        private val INBOX_IDS = listOf("tab_inbox", "inbox_tab", "bottom_tab_inbox", "main_tab_inbox")
        private val INBOX_KEYWORDS = listOf("gelen kutusu", "inbox", "mesajlar", "messages")
        private val HOME_IDS = listOf("tab_home", "home_tab", "bottom_tab_home", "main_tab_home")
        private val HOME_KEYWORDS = listOf("ana sayfa", "home")
        private val PROFILE_IDS = listOf("tab_profile", "profile_tab", "bottom_tab_profile", "main_tab_profile")
        private val PROFILE_KEYWORDS = listOf("profil", "profile")
        private val CREATION_CLICK_KEYWORDS = listOf("oluştur", "create", "video yükle", "upload")

        fun activateCreationGrace(durationMs: Long = CREATION_GRACE_MS) {
            creationGraceUntil = SystemClock.uptimeMillis() + durationMs
            Log.i(TAG, "TikTok video yükleme/oluşturma izni aktif (${durationMs / 1000L} sn).")
        }

        internal fun isBottomNavTabClick(
            service: AccessibilityService,
            rootNode: AccessibilityNodeInfo,
            event: AccessibilityEvent
        ): Boolean {
            if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return false
            val src = event.source ?: return false

            val winRect = Rect()
            rootNode.getBoundsInScreen(winRect)
            val w = winRect.width()
            val h = maxOf(winRect.height(), InstagramCommon.getScreenHeight(service, rootNode))
            if (w <= 0 || h <= 0) return false

            val srcRect = Rect()
            src.getBoundsInScreen(srcRect)
            if (srcRect.width() <= 0 || srcRect.height() <= 0) return false
            if (srcRect.exactCenterY() < h * 0.78f) return false

            val allTabIds = HOME_IDS + INBOX_IDS + PROFILE_IDS
            val allTabKeywords = HOME_KEYWORDS + INBOX_KEYWORDS + PROFILE_KEYWORDS

            val labels = ArrayList<String>(6)
            var isTabId = false
            var cur: AccessibilityNodeInfo? = src
            var depth = 0
            while (cur != null && depth < 3) {
                val vid = cur.viewIdResourceName?.lowercase() ?: ""
                if (allTabIds.any { vid.contains(it) }) {
                    isTabId = true
                    break
                }
                cur.text?.toString()?.let { labels.add(it) }
                cur.contentDescription?.toString()?.let { labels.add(it) }
                cur = try { cur.parent } catch (_: Exception) { null }
                depth++
            }
            event.contentDescription?.toString()?.let { labels.add(it) }
            for (t in event.text) {
                t?.toString()?.let { labels.add(it) }
            }

            if (isTabId) return true
            return labels.any { raw ->
                val norm = raw.trim().lowercase()
                    .replace(", seçildi", "")
                    .replace(", seçili değil", "")
                    .replace(", seçili", "")
                    .replace(", selected", "")
                    .replace(", not selected", "")
                    .replace(", sekme", "")
                    .replace(", tab", "")
                    .trim()
                norm.isNotEmpty() && allTabKeywords.any { kw ->
                    norm == kw || norm.startsWith("$kw,") || norm.startsWith("$kw ") || norm.startsWith("$kw\n")
                }
            }
        }

        internal fun isCreationOrUploadClick(
            service: AccessibilityService,
            rootNode: AccessibilityNodeInfo,
            event: AccessibilityEvent
        ): Boolean {
            if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return false

            // YALNIZCA alt gezinme çubuğu (bottom bar) görünürken + (Oluştur) etiket ve koordinatını kontrol et!
            // DM sohbeti veya tam ekran video içindeki "Oluştur"/"Create" butonları asla 300 sn modunu açmasın.
            val hasBottomNavBar = NodeUtils.findBottomNavTab(rootNode, INBOX_IDS, INBOX_KEYWORDS) != null ||
                NodeUtils.findBottomNavTab(rootNode, HOME_IDS, HOME_KEYWORDS) != null ||
                NodeUtils.findBottomNavTab(rootNode, PROFILE_IDS, PROFILE_KEYWORDS) != null
            if (!hasBottomNavBar) return false

            val src = event.source

            val labels = ArrayList<String>(6)
            var cur: AccessibilityNodeInfo? = src
            var depth = 0
            while (cur != null && depth < 3) {
                cur.text?.toString()?.let { labels.add(it) }
                cur.contentDescription?.toString()?.let { labels.add(it) }
                cur = try { cur.parent } catch (_: Exception) { null }
                depth++
            }
            event.contentDescription?.toString()?.let { labels.add(it) }
            for (t in event.text) {
                t?.toString()?.let { labels.add(it) }
            }

            if (labels.any { raw ->
                    val lower = raw.lowercase()
                    CREATION_CLICK_KEYWORDS.any { kw -> lower.contains(kw) }
                }
            ) {
                return true
            }

            if (src != null) {
                val winRect = Rect()
                rootNode.getBoundsInScreen(winRect)
                val w = winRect.width()
                val h = maxOf(winRect.height(), InstagramCommon.getScreenHeight(service, rootNode))
                if (w > 0 && h > 0) {
                    val srcRect = Rect()
                    src.getBoundsInScreen(srcRect)
                    if (srcRect.width() > 0 && srcRect.height() > 0) {
                        val cx = srcRect.exactCenterX()
                        val cy = srcRect.exactCenterY()
                        if (cx in (w * 0.35f)..(w * 0.65f) && cy >= h * 0.84f) {
                            return true
                        }
                    }
                }
            }
            return false
        }

        internal fun updateCreationGraceFromClick(
            service: AccessibilityService,
            rootNode: AccessibilityNodeInfo,
            event: AccessibilityEvent
        ) {
            if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
            if (isBottomNavTabClick(service, rootNode, event)) {
                if (creationGraceUntil != 0L) {
                    creationGraceUntil = 0L
                    Log.i(TAG, "TikTok + yükleme izin zamanlayıcısı sıfırlandı (alt sekme tıklandı).")
                }
                return
            }
            if (isCreationOrUploadClick(service, rootNode, event)) {
                activateCreationGrace()
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingRetryRunnable: Runnable? = null
    private var lastTabClickTime: Long = 0L
    private var inboxRetryAttempts: Int = 0
    private var nullTabPollCount: Int = 0
    private var retrySessionStartTime: Long = 0L
    private var sessionCooldownUntil: Long = 0L
    private var lastUserInteractionTime: Long = 0L
    private var lastGestureTapTime: Long = 0L
    private var hasDispatchedSingleTapFallback: Boolean = false
    private var hasClickedInboxTab: Boolean = false

    fun handle(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        event: AccessibilityEvent,
        isFromDm: Boolean
    ): Boolean {
        if (!preferences.isTikTokEnabledSync()) {
            cancelPendingRetry()
            return false
        }

        val now = SystemClock.uptimeMillis()

        // Kullanıcının aktif dokunma/kaydırma zamanını izle (sentetik tap çakışmasını önler)
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED
        ) {
            lastUserInteractionTime = now
        }

        // + (Oluştur / Create) veya alt bar sekme tıklamalarını takip et
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            updateCreationGraceFromClick(service, rootNode, event)
        }

        // + butonuna basıldıktan sonraki 5 dakika boyunca (veya alt sekmeye tekrar basılana kadar)
        // TikTok video yükleme/galeri/düzenleme ekranları %100 serbest!
        if (now < creationGraceUntil) {
            cancelPendingRetry()
            return false
        }

        // Video yükleme / galeri / düzenleme / paylaşım ekranlarında kesinlikle müdahale etme!
        if (TikTokDmGuard.isTikTokCreationOrUploadScreen(rootNode)) {
            cancelPendingRetry()
            return false
        }

        val inboxTab = NodeUtils.findBottomNavTab(rootNode, INBOX_IDS, INBOX_KEYWORDS)
        val homeTab = NodeUtils.findBottomNavTab(rootNode, HOME_IDS, HOME_KEYWORDS)
        val profileTab = NodeUtils.findBottomNavTab(rootNode, PROFILE_IDS, PROFILE_KEYWORDS)

        val inboxSelected = inboxTab != null && NodeUtils.isNodeSelected(inboxTab)
        val profileSelected = profileTab != null && NodeUtils.isNodeSelected(profileTab)
        val homeSelected = homeTab != null && NodeUtils.isNodeSelected(homeTab)

        // Üst %32 metin kontrolü: "Arkadaşlar" / "Takip Edilenler" yalnızca alt gezinme çubuğu
        // görünürken ana akış sayılır (Profil -> Takip Edilenler / Arkadaşlar alt listeleri hariç!).
        val hasAnyBottomNavTab = inboxTab != null || homeTab != null || profileTab != null
        val explicitForYouAtTop = NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.32f,
            "sizin için", "for you"
        )
        val secondaryFeedTabAtTop = hasAnyBottomNavTab && NodeUtils.hasVisibleTextInRegion(
            rootNode, 0f, 0.32f,
            "arkadaşlar", "friends", "takip edilenler", "following"
        )
        val forYouVisibleAtTop = explicitForYouAtTop || secondaryFeedTabAtTop

        // Kullanıcı Ana Sayfa'ya geçtiğinde veya üstte "Sizin İçin" / "For You" / "Takip Edilenler" / "Following"
        // görünüyorsa eski DM kilidini bekletmeden temizle (sohbet/Gelen Kutusu ekranı hariç!)
        val onStrictDmScreen = TikTokDmGuard.isDmScreenQuickCheck(rootNode) ||
            TikTokDmGuard.hasBottomChatEditTextOrTopChatHeader(rootNode) ||
            inboxSelected
        if (!isFromDm && !onStrictDmScreen && !profileSelected && (homeSelected || forYouVisibleAtTop)) {
            TikTokDmGuard.isDmSessionLocked = false
            TikTokDmGuard.dmStickyLockUntil = 0L
            TikTokDmGuard.lastDmActiveTime = 0L
        }

        // TikTokDmGuard.isDmSessionLocked aktifken TikTokFeedGuard kesinlikle devreye girmez!
        if (isFromDm || TikTokDmGuard.isDmSessionLocked) {
            cancelPendingRetry()
            return false
        }

        // KESİN SOHBET & GELEN KUTUSU KORUMASI:
        // Gerçekten aktif bir DM sohbeti veya Gelen Kutusu ekranındaysak ASLA dokunma!
        if (onStrictDmScreen) {
            TikTokDmGuard.markDmSessionActive()
            resetRetryState()
            return false
        }

        // Profil sekmesindeysek serbest bırak
        if (profileSelected) {
            TikTokDmGuard.isDmSessionLocked = false
            resetRetryState()
            return false
        }

        // Kamera veya arama ekranı kontrolü
        if (NodeUtils.hasVisibleViewId(rootNode, "search_input", "et_search", "camera_view")) {
            cancelPendingRetry()
            return false
        }

        // Ana Sayfa seçili VEYA üstte ana akış başlığı görünüyorsa Gelen Kutusu sekmesine geçir
        if (!homeSelected && !forYouVisibleAtTop) {
            resetRetryState()
            return false
        }

        if (now < sessionCooldownUntil) {
            return false
        }

        val immediateOnTabAppear = inboxTab != null && !hasClickedInboxTab
        return attemptSwitchToInbox(service, rootNode, inboxTab, immediateOnTabAppear)
    }

    private fun attemptSwitchToInbox(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        inboxTab: AccessibilityNodeInfo?,
        immediateClick: Boolean = false
    ): Boolean {
        val now = SystemClock.uptimeMillis()

        if (retrySessionStartTime == 0L) {
            retrySessionStartTime = now
        }

        // Sert zaman aşımı: bir yönlendirme oturumu en fazla 2.5 sn sürebilir (süresiz döngü imkânsız)
        if (now - retrySessionStartTime >= RETRY_SESSION_TIMEOUT_MS) {
            Log.w(TAG, "TikTok Inbox yönlendirme zaman aşımı (${RETRY_SESSION_TIMEOUT_MS}ms); denemeler durduruldu.")
            resetRetryState()
            sessionCooldownUntil = now + POST_SESSION_COOLDOWN_MS
            return false
        }

        // 250ms aralıklarla en fazla MAX_INBOX_RETRIES (4) deneme:
        //  - 1-2. deneme: yalnızca ACTION_CLICK (dokunma iptali yaratmaz)
        //  - 3. deneme: kullanıcı son 350ms'de dokunmadıysa ve bu oturumda henüz sentetik tap atılmadıysa
        //    EN FAZLA 1 KEZ tekil dispatchGesture fallback (asla tekrarlı döngü yok!)
        //  - 4. deneme: ACTION_CLICK -> hâlâ geçilmediyse tek seferlik güvenli GLOBAL_ACTION_BACK + bekleme
        if (inboxRetryAttempts < MAX_INBOX_RETRIES) {
            if (immediateClick || now - lastTabClickTime >= INBOX_RETRY_INTERVAL_MS || lastTabClickTime == 0L) {
                lastTabClickTime = now

                if (inboxTab != null) {
                    nullTabPollCount = 0
                    inboxRetryAttempts++
                    hasClickedInboxTab = true

                    val canUseSingleTapFallback = inboxRetryAttempts == 3 &&
                        !hasDispatchedSingleTapFallback &&
                        (now - lastGestureTapTime >= SINGLE_TAP_GESTURE_COOLDOWN_MS) &&
                        (now - lastUserInteractionTime >= USER_INTERACTION_QUIET_MS) &&
                        isNodeInSafeBottomBar(service, rootNode, inboxTab)

                    val switched = if (canUseSingleTapFallback) {
                        hasDispatchedSingleTapFallback = true
                        lastGestureTapTime = now
                        val tapped = dispatchTapOnNode(service, inboxTab)
                        if (!tapped) clickTabWithParents(inboxTab) else true
                    } else {
                        clickTabWithParents(inboxTab)
                    }

                    if (switched) {
                        preferences.recordBlock("TikTok")
                        val method = if (canUseSingleTapFallback) "single dispatchGesture TAP" else "ACTION_CLICK"
                        Log.i(TAG, "SAFELY SWITCHED ($method, deneme $inboxRetryAttempts/$MAX_INBOX_RETRIES): TikTok Gelen Kutusu sekmesine geçildi.")
                    } else {
                        Log.w(TAG, "TikTok Inbox geçişi yanıt vermedi (deneme $inboxRetryAttempts/$MAX_INBOX_RETRIES), ${INBOX_RETRY_INTERVAL_MS}ms sonra yeniden denenecek.")
                    }
                } else {
                    nullTabPollCount++
                    if (nullTabPollCount >= MAX_NULL_TAB_POLLS) {
                        Log.w(TAG, "TikTok alt bar (inbox_tab) ${MAX_NULL_TAB_POLLS} kontrolde bulunamadı; döngü durduruldu.")
                        resetRetryState()
                        sessionCooldownUntil = now + POST_SESSION_COOLDOWN_MS
                        return false
                    }
                    Log.d(TAG, "TikTok alt bar (inbox_tab) bekleniyor ($nullTabPollCount/$MAX_NULL_TAB_POLLS).")
                }

                if (inboxRetryAttempts < MAX_INBOX_RETRIES) {
                    scheduleInboxRetry(service)
                }
            }
            return true
        }

        // Üst sınıra ulaşıldı: 1x merkezi güvenli BACK uygula ve bekleme süresine geç
        resetRetryState()
        sessionCooldownUntil = now + POST_SESSION_COOLDOWN_MS
        if (service is ScrollBlockAccessibilityService) {
            service.performSafeGlobalBack("TikTokFeedGuard: $MAX_INBOX_RETRIES Inbox retry sonrası ana akış fallback geri", "TikTok")
        } else {
            if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
                preferences.recordBlock("TikTok")
            }
        }
        return true
    }

    private fun scheduleInboxRetry(service: AccessibilityService) {
        cancelPendingRetry()
        val runnable = Runnable {
            pendingRetryRunnable = null
            val now = SystemClock.uptimeMillis()
            if (!preferences.isProtectionActiveSync() ||
                !preferences.isTikTokEnabledSync() ||
                TikTokDmGuard.isDmSessionLocked ||
                now < creationGraceUntil
            ) {
                resetRetryState()
                return@Runnable
            }
            if (retrySessionStartTime > 0L && now - retrySessionStartTime >= RETRY_SESSION_TIMEOUT_MS) {
                resetRetryState()
                sessionCooldownUntil = now + POST_SESSION_COOLDOWN_MS
                return@Runnable
            }
            val currentRoot = try {
                service.rootInActiveWindow
            } catch (_: Exception) {
                null
            } ?: run {
                resetRetryState()
                return@Runnable
            }

            val pkg = currentRoot.packageName?.toString()?.lowercase() ?: ""
            if (!(pkg == "com.zhiliaoapp.musically" ||
                    pkg == "com.ss.android.ugc.trill" ||
                    pkg == "com.ss.android.ugc.aweme" ||
                    pkg == "com.zhiliaoapp.musically.go" ||
                    pkg == "com.ss.android.ugc.trill.go")
            ) {
                resetRetryState()
                return@Runnable
            }

            if (TikTokDmGuard.isTikTokCreationOrUploadScreen(currentRoot)) {
                resetRetryState()
                return@Runnable
            }

            val inboxTab = NodeUtils.findBottomNavTab(currentRoot, INBOX_IDS, INBOX_KEYWORDS)
            if (TikTokDmGuard.isDmScreenQuickCheck(currentRoot) ||
                TikTokDmGuard.hasBottomChatEditTextOrTopChatHeader(currentRoot) ||
                (inboxTab != null && NodeUtils.isNodeSelected(inboxTab))
            ) {
                TikTokDmGuard.markDmSessionActive()
                resetRetryState()
                return@Runnable
            }

            val profileTab = NodeUtils.findBottomNavTab(currentRoot, PROFILE_IDS, PROFILE_KEYWORDS)
            if (profileTab != null && NodeUtils.isNodeSelected(profileTab)) {
                resetRetryState()
                return@Runnable
            }

            val homeTab = NodeUtils.findBottomNavTab(currentRoot, HOME_IDS, HOME_KEYWORDS)
            val homeSelected = homeTab != null && NodeUtils.isNodeSelected(homeTab)
            val hasAnyBottomNavTab = inboxTab != null || homeTab != null || profileTab != null
            val explicitForYouAtTop = NodeUtils.hasVisibleTextInRegion(
                currentRoot, 0f, 0.32f,
                "sizin için", "for you"
            )
            val secondaryFeedTabAtTop = hasAnyBottomNavTab && NodeUtils.hasVisibleTextInRegion(
                currentRoot, 0f, 0.32f,
                "arkadaşlar", "friends", "takip edilenler", "following"
            )
            val forYouVisibleAtTop = explicitForYouAtTop || secondaryFeedTabAtTop

            if (homeSelected || forYouVisibleAtTop) {
                attemptSwitchToInbox(service, currentRoot, inboxTab)
            } else {
                resetRetryState()
            }
        }
        pendingRetryRunnable = runnable
        mainHandler.postDelayed(runnable, INBOX_RETRY_INTERVAL_MS)
    }

    private fun isNodeInSafeBottomBar(
        service: AccessibilityService,
        rootNode: AccessibilityNodeInfo,
        node: AccessibilityNodeInfo
    ): Boolean {
        if (!node.isVisibleToUser) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() <= 0 || rect.height() <= 0) return false
        val screenHeight = InstagramCommon.getScreenHeight(service, rootNode)
        if (screenHeight <= 0) return false
        return rect.exactCenterY() >= screenHeight * 0.80f
    }

    /**
     * TikTok'un custom ViewGroup alt sekme butonları ACTION_CLICK'i yok saydığında,
     * oturum başına en fazla 1 kez düğmenin ekran merkezine tekil kısa dokunma gönderir.
     */
    private fun dispatchTapOnNode(service: AccessibilityService, node: AccessibilityNodeInfo): Boolean {
        val center = NodeUtils.centerOf(node) ?: return false
        val (cx, cy) = center
        if (cx <= 0f || cy <= 0f) return false
        return try {
            val tapPath = Path().apply { moveTo(cx, cy) }
            val stroke = GestureDescription.StrokeDescription(tapPath, 0L, 35L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            service.dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "dispatchGesture TAP hatası ($cx, $cy)", e)
            false
        }
    }

    /**
     * Alt sekme metin/ikon düğümünün kendisi clickable değilse yukarı doğru 4 ebeveyne kadar
     * çıkarak gerçek tıklanabilir sekme konteynerine ACTION_CLICK gönderir.
     */
    private fun clickTabWithParents(node: AccessibilityNodeInfo): Boolean {
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        var current: AccessibilityNodeInfo? = try { node.parent } catch (_: Exception) { null }
        var depth = 0
        while (current != null && depth < 4) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = try { current.parent } catch (_: Exception) { null }
            depth++
        }
        return NodeUtils.clickNode(node)
    }

    private fun cancelPendingRetry() {
        pendingRetryRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingRetryRunnable = null
    }

    private fun resetRetryState() {
        cancelPendingRetry()
        lastTabClickTime = 0L
        inboxRetryAttempts = 0
        nullTabPollCount = 0
        retrySessionStartTime = 0L
        hasDispatchedSingleTapFallback = false
        hasClickedInboxTab = false
    }

    fun reset(clearCreationGrace: Boolean = true) {
        if (clearCreationGrace) {
            creationGraceUntil = 0L
        }
        sessionCooldownUntil = 0L
        lastUserInteractionTime = 0L
        resetRetryState()
    }
}
