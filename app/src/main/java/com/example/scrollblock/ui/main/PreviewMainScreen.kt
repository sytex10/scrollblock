package com.example.scrollblock.ui.main

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon as AndroidIcon
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.scrollblock.security.PinManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.scrollblock.R
import com.example.scrollblock.compat.HyperOsCompat
import com.example.scrollblock.i18n.AppLanguage
import com.example.scrollblock.i18n.LanguageManager
import com.example.scrollblock.i18n.tl
import com.example.scrollblock.i18n.t
import com.example.scrollblock.service.ShortBanTileService
import com.example.scrollblock.util.AccessibilityUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import com.example.scrollblock.preferences.BlockPreferences
import com.example.scrollblock.theme.emerald.EmeraldThemeTokens

// =============================================================================
// THEME COLOR TOKENS
// =============================================================================
enum class AppThemeMode(val prefValue: String) {
    LIGHT(BlockPreferences.THEME_LIGHT),
    DARK(BlockPreferences.THEME_DARK),
    SYSTEM(BlockPreferences.THEME_SYSTEM);

    companion object {
        fun fromPref(value: String): AppThemeMode = when (value) {
            BlockPreferences.THEME_DARK -> DARK
            BlockPreferences.THEME_SYSTEM -> SYSTEM
            else -> LIGHT
        }
    }
}

data class ThemeColors(
    val bg: Color,
    val surfaceCard: Color,
    val surfaceInner: Color,
    val borderCard: Color,
    val textTitle: Color,
    val textBody: Color,
    val textMuted: Color,
    val navSurface: Color,
    val accentGold: Color = Color(0xFF10B981),
    val statusActive: Color = Color(0xFF10B981),
    val statusDanger: Color = Color(0xFFEF4444),
    val statusDisabled: Color = Color(0xFF64748B)
)

private val DarkThemeColors = EmeraldThemeTokens.DarkEmeraldThemeColors

private val LightThemeColors = EmeraldThemeTokens.LightEmeraldThemeColors

@Composable
fun PreviewMainScreen(
    viewModel: MainScreenViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val isServiceActive by viewModel.isServiceActive.collectAsStateWithLifecycle()
    val isUserProtectionEnabled by viewModel.isUserProtectionEnabled.collectAsStateWithLifecycle()
    val isYouTubeEnabled by viewModel.isYouTubeEnabled.collectAsStateWithLifecycle()
    val isInstagramEnabled by viewModel.isInstagramEnabled.collectAsStateWithLifecycle()
    val isTikTokEnabled by viewModel.isTikTokEnabled.collectAsStateWithLifecycle()
    val isInstagramDmReelsAllowed by viewModel.isInstagramDmReelsAllowed.collectAsStateWithLifecycle()
    val isTikTokDmVideosAllowed by viewModel.isTikTokDmVideosAllowed.collectAsStateWithLifecycle()
    val isInstagramCommentsBlocked by viewModel.isInstagramCommentsBlocked.collectAsStateWithLifecycle()
    val isYouTubeCommentsBlocked by viewModel.isYouTubeCommentsBlocked.collectAsStateWithLifecycle()
    val isTikTokCommentsBlocked by viewModel.isTikTokCommentsBlocked.collectAsStateWithLifecycle()
    val totalBlockedCount by viewModel.totalBlockedCount.collectAsStateWithLifecycle()

    val isBreakActive by viewModel.isBreakActive.collectAsStateWithLifecycle()
    val breakRemainingSeconds by viewModel.breakRemainingSeconds.collectAsStateWithLifecycle()
    val breakDailyLimit by viewModel.breakDailyLimit.collectAsStateWithLifecycle()
    val breakUsedToday by viewModel.breakUsedToday.collectAsStateWithLifecycle()
    val isPinEnabled by viewModel.isPinEnabled.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    val savedThemeStr by viewModel.themeMode.collectAsStateWithLifecycle()
    val themeMode = AppThemeMode.fromPref(savedThemeStr)

    val systemDark = isSystemInDarkTheme()
    val colors = when (themeMode) {
        AppThemeMode.DARK -> DarkThemeColors
        AppThemeMode.LIGHT -> LightThemeColors
        AppThemeMode.SYSTEM -> if (systemDark) DarkThemeColors else LightThemeColors
    }

    // Dialog state
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showFaqDialog by remember { mutableStateOf(false) }
    var showHyperOsGuideDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showTileInfoDialog by remember { mutableStateOf(false) }
    var showPinVerifyDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var isSessionUnlocked by remember { mutableStateOf(false) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pinVerifyReason by remember { mutableStateOf("İşleme devam etmek için PIN kodunuzu girin.") }

    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_PAUSE) {
                isSessionUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Uygulama Açılış Kapısı (App Launch Gate):
    // PIN aktifse ve oturum kilitliyse uygulamanın hiçbir içeriği görünmez,
    // doğrudan tam ekran Ebeveyn PIN doğrulama ekranı gösterilir.
    if (isPinEnabled && !isSessionUnlocked) {
        AppLaunchLockScreen(
            colors = colors,
            onVerify = { pin -> viewModel.verifyPin(pin) },
            onSuccess = {
                isSessionUnlocked = true
            }
        )
        return
    }

    fun requirePin(reason: String = "İşleme devam etmek için PIN kodunuzu girin.", onAllowed: () -> Unit) {
        if (isPinEnabled && !isSessionUnlocked) {
            pinVerifyReason = reason
            pendingAction = onAllowed
            showPinVerifyDialog = true
        } else {
            onAllowed()
        }
    }

    fun requirePinAlways(reason: String = "İşleme devam etmek için lütfen PIN kodunuzu girin.", onAllowed: () -> Unit) {
        if (isPinEnabled) {
            pinVerifyReason = reason
            pendingAction = onAllowed
            showPinVerifyDialog = true
        } else {
            onAllowed()
        }
    }

    // Toast state
    var toastText by remember { mutableStateOf<String?>(null) }
    fun showToast(msg: String) {
        toastText = t(msg)
    }

    // Dynamic Hardware Check (NO manual simulation)
    val isXiaomi = remember { HyperOsCompat.isXiaomiDevice() }

    LaunchedEffect(toastText) {
        if (toastText != null) {
            delay(2200)
            toastText = null
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = colors.bg
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Viewport Content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedTab) {
                        0 -> {
                            val effectiveDailyLimit = if (breakDailyLimit == 0) 0 else breakDailyLimit.coerceAtLeast(2)
                            val remainingBreaks: Int? = if (effectiveDailyLimit == 0) {
                                null
                            } else {
                                (effectiveDailyLimit - breakUsedToday).coerceAtLeast(0)
                            }
                            TabHomeScreen(
                                colors = colors,
                                isServiceActive = isServiceActive,
                                isUserProtectionEnabled = isUserProtectionEnabled,
                                totalBlockedCount = totalBlockedCount,
                                isBreakActive = isBreakActive,
                                breakRemainingSeconds = breakRemainingSeconds,
                                breakRemainingCount = remainingBreaks ?: 0,
                                canStartBreak = !isBreakActive && (remainingBreaks == null || remainingBreaks > 0),
                                isUnlimitedBreak = remainingBreaks == null,
                                isInstagramEnabled = isInstagramEnabled,
                                isYouTubeEnabled = isYouTubeEnabled,
                                isTikTokEnabled = isTikTokEnabled,
                                onToggleMainProtection = {
                                    if (isBreakActive) {
                                        viewModel.endBreak()
                                        showToast("ShortBan koruması aktif edildi.")
                                    } else {
                                        val isProtectionOn = isServiceActive && isUserProtectionEnabled
                                        if (isProtectionOn) {
                                            requirePinAlways("Korumayı durdurmak için lütfen PIN kodunuzu doğrulayın.") {
                                                viewModel.setUserProtectionEnabled(false)
                                                showToast("ShortBan koruması duraklatıldı.")
                                            }
                                        } else {
                                            if (isServiceActive) {
                                                viewModel.setUserProtectionEnabled(true)
                                                showToast("ShortBan koruması aktif edildi.")
                                            } else {
                                                AccessibilityUtils.openAccessibilitySettings(context)
                                            }
                                        }
                                    }
                                },
                                onTriggerBreak = {
                                    if (isBreakActive) {
                                        viewModel.endBreak()
                                    } else {
                                        BlockPreferences.getInstance(context).setBreakDailyLimit(5)
                                        viewModel.startBreak()
                                        showToast("5 dakikalık mola başladı.")
                                    }
                                }
                            )
                        }

                        1 -> TabBlockingScreen(
                            colors = colors,
                            isInstagramEnabled = isInstagramEnabled,
                            isInstagramDmAllowed = isInstagramDmReelsAllowed,
                            isInstagramCommentsBlocked = isInstagramCommentsBlocked,
                            isYouTubeEnabled = isYouTubeEnabled,
                            isYouTubeCommentsBlocked = isYouTubeCommentsBlocked,
                            isTikTokEnabled = isTikTokEnabled,
                            isTikTokDmAllowed = isTikTokDmVideosAllowed,
                            isTikTokCommentsBlocked = isTikTokCommentsBlocked,
                            onToggleInstagram = { target -> viewModel.setInstagramEnabled(target) },
                            onToggleInstagramDm = { target -> viewModel.setInstagramDmReelsAllowed(target) },
                            onToggleInstagramComments = { target -> viewModel.setInstagramCommentsBlocked(target) },
                            onToggleYouTube = { target -> viewModel.setYouTubeEnabled(target) },
                            onToggleYouTubeComments = { target -> viewModel.setYouTubeCommentsBlocked(target) },
                            onToggleTikTok = { target -> viewModel.setTikTokEnabled(target) },
                            onToggleTikTokDm = { target -> viewModel.setTikTokDmVideosAllowed(target) },
                            onToggleTikTokComments = { target -> viewModel.setTikTokCommentsBlocked(target) }
                        )

                        2 -> TabSecurityScreen(
                            colors = colors,
                            isServiceActive = isServiceActive,
                            isPinEnabled = isPinEnabled,
                            isXiaomiDevice = isXiaomi,
                            onOpenAccessibility = { AccessibilityUtils.openAccessibilitySettings(context) },
                            onOpenBattery = {
                                val opened = HyperOsCompat.openBatteryOptimizationSettings(context)
                                if (!opened) showToast("Pil ayarları açılamadı")
                            },
                            onOpenAutostart = {
                                val opened = HyperOsCompat.openAutostartSettings(context)
                                if (!opened) showToast("Otomatik başlatma ayarı açılamadı")
                            },
                            onOpenPrivacy = { showPrivacyDialog = true },
                            onOpenGuide = { showGuideDialog = true },
                            onSetupPin = { showPinSetupDialog = true },
                            onChangePin = {
                                requirePinAlways("PIN değiştirmek için lütfen mevcut PIN kodunuzu doğrulayın.") {
                                    showPinSetupDialog = true
                                }
                            },
                            onDisablePin = {
                                requirePinAlways("PIN korumasını kapatmak için lütfen mevcut PIN kodunuzu doğrulayın.") {
                                    viewModel.disablePin()
                                    isSessionUnlocked = false
                                    showToast("Güvenlik PIN koruması devre dışı bırakıldı.")
                                }
                            }
                        )

                        3 -> TabSettingsScreen(
                            colors = colors,
                            isXiaomiDevice = isXiaomi,
                            currentThemeMode = themeMode,
                            onOpenThemeDialog = { showThemeDialog = true },
                            onOpenLanguageDialog = { showLanguageDialog = true },
                            onOpenTileAction = {
                                // Buton ASLA tepkisiz kalmaz: Android 13+ sistem penceresi denenir;
                                // sistem yanıt vermezse / reddederse / desteklemiyorsa adım adım rehber açılır.
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val sbm = context.getSystemService(StatusBarManager::class.java)
                                    if (sbm == null) {
                                        showTileInfoDialog = true
                                    } else {
                                        var callbackReceived = false
                                        try {
                                            sbm.requestAddTileService(
                                                ComponentName(context, ShortBanTileService::class.java),
                                                context.getString(R.string.app_name),
                                                AndroidIcon.createWithResource(context, R.drawable.ic_quick_settings_tile),
                                                ContextCompat.getMainExecutor(context)
                                            ) { resultCode ->
                                                callbackReceived = true
                                                when (resultCode) {
                                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                                        showToast(tl("Hızlı Ayarlar kutucuğu eklendi!", "Quick Settings tile added!"))
                                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                                        showToast(tl("ShortBan kutucuğu zaten bildirim panelinizde ekli.", "The ShortBan tile is already in your Quick Settings."))
                                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                                                        showToast(tl("Kutucuk eklenmedi.", "Tile was not added."))
                                                    else -> showTileInfoDialog = true // Hata kodları (ör. HyperOS/One UI desteklemiyor)
                                                }
                                            }
                                            // Bazı ROM'lar (MIUI/HyperOS vb.) isteği sessizce yok sayar -> 1.5 sn içinde yanıt yoksa rehberi göster
                                            Handler(Looper.getMainLooper()).postDelayed({
                                                if (!callbackReceived) showTileInfoDialog = true
                                            }, 1500L)
                                        } catch (e: Exception) {
                                            showTileInfoDialog = true
                                        }
                                    }
                                } else {
                                    showTileInfoDialog = true
                                }
                            },
                            onOpenFaq = { showFaqDialog = true },
                            onOpenHyperOsGuide = { showHyperOsGuideDialog = true },
                            onOpenFeedback = { showFeedbackDialog = true },
                            onOpenPrivacy = { showPrivacyDialog = true },
                            onOpenAbout = { showAboutDialog = true }
                        )
                    }
                }

                // Bottom Navigation
                BottomNavigationBar(
                    colors = colors,
                    selectedTab = selectedTab,
                    onSelectTab = { target ->
                        if (target == 0) {
                            selectedTab = 0
                        } else {
                            requirePin("Bu sekmeye erişmek için lütfen PIN kodunuzu girin.") {
                                selectedTab = target
                            }
                        }
                    }
                )
            }

            // Floating Toast Notification
            AnimatedVisibility(
                visible = toastText != null,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colors.surfaceInner,
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentGold),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_status_active),
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = toastText ?: "",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textTitle
                        )
                    }
                }
            }

            // In-App Modals
            if (showPrivacyDialog) {
                InAppPrivacyPolicyDialog(colors = colors, onDismiss = { showPrivacyDialog = false })
            }

            if (showGuideDialog) {
                InAppGuideDialog(colors = colors, onDismiss = { showGuideDialog = false })
            }

            if (showFaqDialog) {
                InAppFaqDialog(colors = colors, onDismiss = { showFaqDialog = false })
            }

            if (showHyperOsGuideDialog) {
                InAppHyperOsGuideDialog(
                    colors = colors,
                    onDismiss = { showHyperOsGuideDialog = false },
                    onOpenAutostart = { HyperOsCompat.openAutostartSettings(context) },
                    onOpenBattery = { HyperOsCompat.openBatteryOptimizationSettings(context) }
                )
            }

            if (showFeedbackDialog) {
                InAppFeedbackDialog(
                    colors = colors,
                    onDismiss = { showFeedbackDialog = false },
                    onSuccess = { showToast("Geri bildiriminiz başarıyla iletildi!") },
                    onError = { showToast("Gönderilemedi, lütfen tekrar deneyin.") }
                )
            }

            if (showLanguageDialog) {
                LanguagePickerDialog(
                    colors = colors,
                    onDismiss = { showLanguageDialog = false },
                    onSelectLanguage = { lang ->
                        showLanguageDialog = false
                        if (lang != null) {
                            LanguageManager.setLanguage(context, lang)
                            showToast(
                                if (lang == AppLanguage.TR) "Dil değiştirildi: Türkçe"
                                else "Language changed: English"
                            )
                        } else {
                            // Sistem varsayılanı
                            LanguageManager.setLanguage(context, if (java.util.Locale.getDefault().language.startsWith("tr")) AppLanguage.TR else AppLanguage.EN)
                            showToast("Sistem dili uygulandı.")
                        }
                    }
                )
            }

            if (showThemeDialog) {
                ThemePickerDialog(
                    colors = colors,
                    currentTheme = themeMode,
                    onDismiss = { showThemeDialog = false },
                    onSelectTheme = { selected ->
                        viewModel.setThemeMode(selected.prefValue)
                        showThemeDialog = false
                        showToast("Tema güncellendi.")
                    }
                )
            }

            if (showTileInfoDialog) {
                TileInstructionDialog(colors = colors, onDismiss = { showTileInfoDialog = false })
            }

            if (showPinVerifyDialog) {
                PinVerificationDialog(
                    colors = colors,
                    reason = pinVerifyReason,
                    onDismiss = {
                        showPinVerifyDialog = false
                        pendingAction = null
                    },
                    onVerify = { pin ->
                        viewModel.verifyPin(pin)
                    },
                    onSuccess = {
                        showPinVerifyDialog = false
                        isSessionUnlocked = true
                        val action = pendingAction
                        pendingAction = null
                        action?.invoke()
                        showToast("PIN doğrulandı.")
                    }
                )
            }

            if (showPinSetupDialog) {
                PinSetupDialog(
                    colors = colors,
                    onDismiss = { showPinSetupDialog = false },
                    onPinCreated = { pin ->
                        val ok = viewModel.setPin(pin)
                        showPinSetupDialog = false
                        if (ok) {
                            isSessionUnlocked = true
                            showToast("Güvenlik PIN kodu başarıyla oluşturuldu ve kilit aktif edildi.")
                        } else {
                            showToast("PIN oluşturulamadı, lütfen tekrar deneyin.")
                        }
                    }
                )
            }

            if (showAboutDialog) {
                InAppAboutDialog(colors = colors, onDismiss = { showAboutDialog = false })
            }
        }
    }
}

// =============================================================================
// TAB 0: ANA SAYFA (DASHBOARD - NO-SCROLL SINGLE SCREEN FIT)
// =============================================================================
@Composable
private fun TabHomeScreen(
    colors: ThemeColors,
    isServiceActive: Boolean,
    isUserProtectionEnabled: Boolean,
    totalBlockedCount: Int,
    isBreakActive: Boolean,
    breakRemainingSeconds: Long,
    breakRemainingCount: Int,
    canStartBreak: Boolean,
    isUnlimitedBreak: Boolean,
    isInstagramEnabled: Boolean,
    isYouTubeEnabled: Boolean,
    isTikTokEnabled: Boolean,
    onToggleMainProtection: () -> Unit,
    onTriggerBreak: () -> Unit
) {
    val scrollState = rememberScrollState()

    val isHeroActive = isServiceActive && isUserProtectionEnabled && !isBreakActive
    val breakAmber = Color(0xFFD97706)
    val breakAmberBg = Color(0xFFF59E0B).copy(alpha = 0.14f)
    val breakAmberBorder = Color(0xFFF59E0B).copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Üst Bar & Logo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val logoRes = if (colors.bg == Color(0xFFF8FAFC)) R.drawable.shortban_logo_light else R.drawable.shortban_logo_dark
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = "ShortBan Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("SHORT", fontSize = 20.sp, fontWeight = FontWeight.Black, color = colors.textTitle, letterSpacing = (-0.5).sp)
                    Text("BAN", fontSize = 20.sp, fontWeight = FontWeight.Black, color = colors.accentGold, letterSpacing = (-0.5).sp)
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isBreakActive) breakAmberBg else colors.surfaceInner,
                border = androidx.compose.foundation.BorderStroke(1.dp, if (isBreakActive) breakAmberBorder else colors.borderCard)
            ) {
                val badgeText = t(if (isBreakActive) "○ MOLADA" else if (!isServiceActive) "● GEREKLİ" else if (!isUserProtectionEnabled) "○ PASİF" else "● AKTİF")
                val badgeColor = if (isBreakActive) breakAmber else if (!isServiceActive) colors.statusDanger else if (!isUserProtectionEnabled) colors.textMuted else colors.statusActive
                Text(
                    text = badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // 2. Hero Durum Kartı (Mola aktifken Canlı Mola Sayacı Kartına dönüşür)
        if (isBreakActive) {
            val safeSec = breakRemainingSeconds.coerceAtLeast(0L)
            val mins = safeSec / 60L
            val secs = safeSec % 60L
            val countdownText = "%02d:%02d".format(mins, secs)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.4.dp, breakAmberBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(breakAmber),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_break_timer),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = t("Geçici Mola Aktif"),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textTitle
                            )
                            Text(
                                text = countdownText,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = breakAmber,
                                letterSpacing = 1.sp
                            )
                        }

                        Switch(
                            checked = true,
                            onCheckedChange = { onTriggerBreak() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = breakAmber,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = colors.statusDisabled
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = t("Süre bitince koruma otomatik devam eder."),
                            fontSize = 11.sp,
                            color = colors.textMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onTriggerBreak,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = breakAmber,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = t("Molayı Bitir"),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.2.dp, colors.borderCard)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isHeroActive) colors.accentGold else colors.statusDisabled),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_nav_shield),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        val heroTitle = t(if (!isServiceActive) "Servis Gerekli" else if (!isUserProtectionEnabled) "Koruma Duraklatıldı" else "Koruma Aktif")
                        val heroSubtitle = t(
                            if (!isServiceActive) "Erişilebilirlik iznini açmak için dokunun."
                            else if (!isUserProtectionEnabled) "Korumayı başlatmak için dokunun."
                            else "Dikey videolar arka planda engelleniyor."
                        )
                        Text(
                            text = heroTitle,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textTitle
                        )
                        Text(
                            text = heroSubtitle,
                            fontSize = 11.sp,
                            color = colors.textMuted,
                            lineHeight = 14.sp
                        )
                    }

                    Switch(
                        checked = isHeroActive,
                        onCheckedChange = { onToggleMainProtection() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.statusActive,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = colors.statusDisabled
                        )
                    )
                }
            }
        }

        // 3. İstatistik Kutuları (Birebir Eşit Yükseklik ve Kusursuz Simetrik Düzen)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Kutu 1: Toplam Engellenen İçerik
            Card(
                modifier = Modifier
                    .weight(1f)
                    .height(90.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_stat_blocked_content),
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(t("ENGELLENEN"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                    }
                    Text("$totalBlockedCount", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.textTitle)
                    Text(t("Kısa video engellendi"), fontSize = 9.5.sp, color = colors.textMuted, maxLines = 1)
                }
            }

            // Kutu 2: Kazanılan Tahmini Süre
            val minutesSaved = (totalBlockedCount * 45) / 60
            val formattedSavedTime = if (minutesSaved >= 60) {
                val hours = minutesSaved / 60
                val remMinutes = minutesSaved % 60
                tl("${hours} sa ${remMinutes} dk", "${hours}h ${remMinutes}m")
            } else {
                tl("$minutesSaved dk", "$minutesSaved min")
            }
            Card(
                modifier = Modifier
                    .weight(1f)
                    .height(90.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_stat_time_saved),
                            contentDescription = null,
                            tint = colors.accentGold,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(t("KAZANILAN"), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                    }
                    Text(formattedSavedTime, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.textTitle)
                    Text(t("Tahmini zaman tasarrufu"), fontSize = 9.5.sp, color = colors.textMuted, maxLines = 1)
                }
            }
        }

        // 4. Korunan Platformlar (Kompakt Yatay / Dikey Özet Kartı)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactPlatformRow("Instagram Reels", R.drawable.ic_platform_instagram, isInstagramEnabled, colors)
                HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
                CompactPlatformRow("YouTube Shorts", R.drawable.ic_platform_youtube, isYouTubeEnabled, colors)
                HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
                CompactPlatformRow("TikTok", R.drawable.ic_platform_tiktok, isTikTokEnabled, colors)
            }
        }

        // 5. Geçici Mola Kartı (Mola aktifken gizlenir, çift görünüm olmaz)
        if (!isBreakActive) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_break_timer),
                                contentDescription = null,
                                tint = colors.accentGold,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = t("Geçici Mola Başlat"),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textTitle
                            )
                        }
                        val safeRemaining = breakRemainingCount.coerceAtLeast(0)
                        Text(
                            text = if (isUnlimitedBreak) {
                                tl("5 dakika mola (Sınırsız).", "5-minute break (Unlimited).")
                            } else {
                                tl("5 dakika mola (Kalan: $safeRemaining).", "5-minute break (Remaining: $safeRemaining).")
                            },
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }

                    Button(
                        onClick = onTriggerBreak,
                        enabled = canStartBreak,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGold,
                            contentColor = Color.White,
                            disabledContainerColor = colors.textMuted.copy(alpha = 0.25f),
                            disabledContentColor = colors.textMuted
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = t("Mola Ver"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPlatformRow(name: String, iconRes: Int, isEnabled: Boolean, colors: ThemeColors) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = colors.accentGold,
                modifier = Modifier.size(16.dp)
            )
            Text(t(name), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isEnabled) colors.statusActive.copy(alpha = 0.15f) else colors.statusDisabled.copy(alpha = 0.18f))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = t(if (isEnabled) "KORUMADA" else "DEVRE DIŞI"),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isEnabled) colors.statusActive else colors.textMuted
            )
        }
    }
}

// =============================================================================
// TAB 1: ENGELLEME KALKANLARI
// =============================================================================
@Composable
private fun TabBlockingScreen(
    colors: ThemeColors,
    isInstagramEnabled: Boolean,
    isInstagramDmAllowed: Boolean,
    isInstagramCommentsBlocked: Boolean,
    isYouTubeEnabled: Boolean,
    isYouTubeCommentsBlocked: Boolean,
    isTikTokEnabled: Boolean,
    isTikTokDmAllowed: Boolean,
    isTikTokCommentsBlocked: Boolean,
    onToggleInstagram: (Boolean) -> Unit,
    onToggleInstagramDm: (Boolean) -> Unit,
    onToggleInstagramComments: (Boolean) -> Unit,
    onToggleYouTube: (Boolean) -> Unit,
    onToggleYouTubeComments: (Boolean) -> Unit,
    onToggleTikTok: (Boolean) -> Unit,
    onToggleTikTokDm: (Boolean) -> Unit,
    onToggleTikTokComments: (Boolean) -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Engelleme "), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.textTitle)
                Text(t("Kalkanları"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.accentGold)
            }
            Text(
                t("Platform bazlı bağımsız kuralları yönetin."),
                fontSize = 11.5.sp,
                color = colors.textMuted
            )
        }

        // Instagram Group
        RuleGroupCard(colors, "INSTAGRAM KURALLARI", R.drawable.ic_platform_instagram) {
            SwitchRuleRow(colors, "Reels Akışını Engelle", "Reels sekmesini ve tam ekran videoları anında engeller.", isInstagramEnabled, onToggleInstagram)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SwitchRuleRow(colors, "DM Tek-Video İzni", "Mesajlardan gelen tekil videoyu izletir, kaydırmayı engeller.", isInstagramDmAllowed, onToggleInstagramDm)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SwitchRuleRow(colors, "Yorumları Kapat", "Gönderi ve Reels yorum sayfalarını anında kapatır.", isInstagramCommentsBlocked, onToggleInstagramComments)
        }

        // YouTube Group
        RuleGroupCard(colors, "YOUTUBE KURALLARI", R.drawable.ic_platform_youtube) {
            SwitchRuleRow(colors, "Shorts Akışını Engelle", "Shorts sekmesini algılayıp doğrudan Ana Sayfa'ya döner.", isYouTubeEnabled, onToggleYouTube)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SwitchRuleRow(colors, "Shorts Yorumlarını Kapat", "Video altı yorum paneli açıldığında anında kapatır.", isYouTubeCommentsBlocked, onToggleYouTubeComments)
        }

        // TikTok Group
        RuleGroupCard(colors, "TIKTOK KURALLARI", R.drawable.ic_platform_tiktok) {
            SwitchRuleRow(colors, "Ana Akışı Engelle", "Açıldığı anda Gelen Kutusu sekmesine yönlendirir.", isTikTokEnabled, onToggleTikTok)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SwitchRuleRow(colors, "DM Video İzni", "Mesaj içerisindeki tekil videolara izin verir.", isTikTokDmAllowed, onToggleTikTokDm)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SwitchRuleRow(colors, "Yorumları Kapat", "Video altı yorum paneli açıldığında anında kapatır.", isTikTokCommentsBlocked, onToggleTikTokComments)
        }
    }
}

@Composable
private fun RuleGroupCard(
    colors: ThemeColors,
    groupTitle: String,
    iconRes: Int,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = colors.accentGold,
                modifier = Modifier.size(16.dp)
            )
            Text(t(groupTitle), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textMuted, letterSpacing = 0.5.sp)
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRuleRow(
    colors: ThemeColors,
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t(title), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
            Text(t(desc), fontSize = 11.sp, color = colors.textMuted, lineHeight = 14.5.sp)
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.statusActive,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = colors.statusDisabled
            )
        )
    }
}

// =============================================================================
// TAB 2: GÜVENLİK & İZİNLER (NO-SCROLL SINGLE SCREEN FIT)
// =============================================================================
@Composable
private fun TabSecurityScreen(
    colors: ThemeColors,
    isServiceActive: Boolean,
    isPinEnabled: Boolean,
    isXiaomiDevice: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenAutostart: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenGuide: () -> Unit,
    onSetupPin: () -> Unit,
    onChangePin: () -> Unit,
    onDisablePin: () -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Üst Başlık
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Güvenlik & "), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.textTitle)
                Text(t("İzinler"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.accentGold)
            }
            Text(
                t("Uygulamanın kesintisiz çalışması için gerekli sistem izinleri."),
                fontSize = 11.5.sp,
                color = colors.textMuted
            )
        }

        // 2. PIN Güvenlik Kartı
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_nav_lock),
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(t("Güvenlik PIN Koruması"), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                        Text(
                            text = t(if (isPinEnabled) "Ayarlar ve dış müdahaleler PIN ile kilitli." else "Yetkisiz değişiklikleri önlemek için PIN belirleyin."),
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isPinEnabled) colors.statusActive.copy(alpha = 0.15f) else colors.statusDisabled.copy(alpha = 0.2f))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = t(if (isPinEnabled) "AKTİF" else "KAPALI"),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isPinEnabled) colors.statusActive else colors.textMuted
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isPinEnabled) {
                        Button(
                            onClick = onSetupPin,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(t("PIN Kodu Belirle"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onDisablePin,
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.statusDisabled.copy(alpha = 0.5f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.statusDisabled),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(t("Kilidi Kapat"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = onChangePin,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(t("PIN Değiştir"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // 3. Sistem İzinleri Kartı (Kompakt ve Dengeli)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Erişilebilirlik
                PermissionRow(
                    colors = colors,
                    iconRes = R.drawable.ic_accessibility_service,
                    title = "Erişilebilirlik Servisi",
                    desc = "Kısa dikey videoları anında algılamak için zorunludur.",
                    statusBadge = if (isServiceActive) "AKTİF" else "GEREKLİ",
                    isActive = isServiceActive,
                    onClick = onOpenAccessibility
                )

                HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))

                // Pil Optimizasyonu
                PermissionRow(
                    colors = colors,
                    iconRes = R.drawable.ic_battery_optimization,
                    title = "Pil Tasarrufu Muafiyeti",
                    desc = "Arka planda sistem tarafından uyutulmayı önler.",
                    statusBadge = "YAPILANDIRILDI",
                    isActive = true,
                    onClick = onOpenBattery
                )

                // Sadece Xiaomi/HyperOS cihazlarda otomatik görünür
                if (isXiaomiDevice) {
                    HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
                    PermissionRow(
                        colors = colors,
                        iconRes = R.drawable.ic_autostart,
                        title = "Xiaomi & HyperOS Otomatik Başlatma",
                        desc = "Telefon yeniden başladığında korumayı devam ettirir.",
                        statusBadge = "YAPILANDIRILDI",
                        isActive = true,
                        onClick = onOpenAutostart
                    )
                }
            }
        }

        // 4. Alt Hızlı İşlem Kartları (Kullanım Rehberi & Gizlilik)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Kullanım Rehberi Butonu
            Card(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenGuide() },
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_help_faq),
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(t("Kullanım Rehberi"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                }
            }

            // Gizlilik Politikası Butonu
            Card(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenPrivacy() },
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_privacy_policy),
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(t("Gizlilik Politikası"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    colors: ThemeColors,
    iconRes: Int,
    title: String,
    desc: String,
    statusBadge: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceInner)
                .border(1.dp, colors.borderCard, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = colors.accentGold,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(t(title), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
            Text(t(desc), fontSize = 10.5.sp, color = colors.textMuted)
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isActive) colors.accentGold else Color(0xFFF59E0B))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = t(statusBadge),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
        }
    }
}

// =============================================================================
// TAB 3: AYARLAR & DESTEK
// =============================================================================
@Composable
private fun TabSettingsScreen(
    colors: ThemeColors,
    isXiaomiDevice: Boolean,
    currentThemeMode: AppThemeMode,
    onOpenThemeDialog: () -> Unit,
    onOpenLanguageDialog: () -> Unit,
    onOpenTileAction: () -> Unit,
    onOpenFaq: () -> Unit,
    onOpenHyperOsGuide: () -> Unit,
    onOpenFeedback: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Uygulama "), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.textTitle)
                Text(t("Ayarları"), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.accentGold)
            }
            Text(
                t("Genel tercihler, bildirim paneli ve yardım merkezi."),
                fontSize = 11.5.sp,
                color = colors.textMuted
            )
        }

        // Section 1: GENEL TERCİHLER
        SettingsGroup(colors, "GENEL TERCİHLER") {
            SettingsMenuRow(colors, R.drawable.ic_language, "Uygulama Dili", "Türkçe / English / Sistem", onClick = onOpenLanguageDialog)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SettingsMenuRow(colors, R.drawable.ic_dark_theme, "Görünüm / Tema", when (currentThemeMode) {
                AppThemeMode.LIGHT -> "Açık Tema (Önerilen)"
                AppThemeMode.DARK -> "Karanlık Tema"
                AppThemeMode.SYSTEM -> "Sistem Varsayılanı"
            }, onClick = onOpenThemeDialog)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SettingsMenuRow(colors, R.drawable.ic_quick_settings_tile, "Hızlı Ayarlar Kutucuğu (Tile)", "Bildirim paneline tek tıkla mola kutucuğu ekle", onClick = onOpenTileAction)
        }

        // Section 2: YARDIM & DESTEK MERKEZİ
        SettingsGroup(colors, "YARDIM & DESTEK MERKEZİ") {
            SettingsMenuRow(colors, R.drawable.ic_help_faq, "Sıkça Sorulan Sorular (SSS)", "Veri güvenliği, gecikmeler ve çözümler", onClick = onOpenFaq)

            // Sadece Xiaomi/Redmi/POCO cihazlarda otomatik görünür
            if (isXiaomiDevice) {
                HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
                SettingsMenuRow(colors, R.drawable.ic_autostart, "Xiaomi & HyperOS Arka Plan Rehberi", "Pil tasarrufu ve kilit ayarları", onClick = onOpenHyperOsGuide)
            }

            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            // UYGULAMA İÇİ FORMSUBMIT GERİ BİLDİRİM MODÜLÜ
            SettingsMenuRow(colors, R.drawable.ic_support_mail, "Uygulama İçi Geri Bildirim Gönder", "Hata bildirimi, gecikme ve öneri paylaşımı", onClick = onOpenFeedback)
        }

        // Section 3: HAKKINDA
        SettingsGroup(colors, "HAKKINDA") {
            SettingsMenuRow(colors, R.drawable.ic_privacy_policy, "Gizlilik Sözleşmesi & Şartlar", "vsolken.com/gizlilik", onClick = onOpenPrivacy)
            HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
            SettingsMenuRow(colors, R.drawable.ic_info_about, "Sürüm Bilgisi", "ShortBan v1.1 (Build 39)", onClick = onOpenAbout)
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SettingsGroup(colors: ThemeColors, title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t(title), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textMuted, letterSpacing = 0.5.sp)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsMenuRow(
    colors: ThemeColors,
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceInner)
                .border(1.dp, colors.borderCard, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = colors.accentGold,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(t(title), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
            Text(t(subtitle), fontSize = 11.sp, color = colors.textMuted)
        }

        Icon(
            painter = painterResource(id = R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

// =============================================================================
// BOTTOM NAVIGATION BAR
// =============================================================================
@Composable
private fun BottomNavigationBar(
    colors: ThemeColors,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(70.dp),
        color = colors.navSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomNavItem(colors, "Ana Sayfa", R.drawable.ic_nav_home, selectedTab == 0) { onSelectTab(0) }
            BottomNavItem(colors, "Engelleme", R.drawable.ic_nav_shield, selectedTab == 1) { onSelectTab(1) }
            BottomNavItem(colors, "Güvenlik", R.drawable.ic_nav_lock, selectedTab == 2) { onSelectTab(2) }
            BottomNavItem(colors, "Ayarlar", R.drawable.ic_nav_settings, selectedTab == 3) { onSelectTab(3) }
        }
    }
}

@Composable
private fun BottomNavItem(
    colors: ThemeColors,
    label: String,
    iconRes: Int,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp, 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isSelected) colors.accentGold.copy(alpha = 0.18f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = label,
                tint = if (isSelected) colors.accentGold else colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = t(label),
            fontSize = 10.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) colors.accentGold else colors.textMuted
        )
    }
}

// =============================================================================
// MODAL DIALOGS
// =============================================================================

// 1. IN-APP FEEDBACK (FORMSUBMIT.CO API INTEGRATION)
@Composable
private fun InAppFeedbackDialog(
    colors: ThemeColors,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit,
    onError: () -> Unit
) {
    val categories = listOf("Hata Bildirimi", "Engelleme Gecikmesi", "Özellik Önerisi", "Genel Görüş")
    var selectedCategory by remember { mutableStateOf(categories[0]) }
    var feedbackMessage by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var isSentSuccess by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val deviceInfo = remember {
        "Model: ${Build.MANUFACTURER} ${Build.MODEL} | Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | ROM: ${HyperOsCompat.getRomVersion()} | Sürüm: ShortBan v1.1 (Build 39)"
    }

    Dialog(onDismissRequest = { if (!isSending) onDismiss() }) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("Geri Bildirim Gönder"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                    if (!isSending) {
                        TextButton(onClick = onDismiss) {
                            Text(t("Kapat"), color = colors.textMuted)
                        }
                    }
                }

                if (isSentSuccess) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_status_active),
                            contentDescription = null,
                            tint = colors.statusActive,
                            modifier = Modifier.size(54.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(t("Geri Bildiriminiz Alındı!"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            t("Mesajınız doğrudan geliştirici ekibine ulaştırıldı. ShortBan'ı geliştirmemize katkı sağladığınız için teşekkür ederiz."),
                            fontSize = 12.sp,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            lineHeight = 17.sp
                        )
                    }

                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold, contentColor = Color.White)
                    ) {
                        Text(t("Kapat"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(t("Kategori Seçin:"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.take(2).forEach { cat ->
                                CategoryChip(colors, cat, selectedCategory == cat) { selectedCategory = cat }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.drop(2).forEach { cat ->
                                CategoryChip(colors, cat, selectedCategory == cat) { selectedCategory = cat }
                            }
                        }

                        Text(t("Mesajınız:"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                        OutlinedTextField(
                            value = feedbackMessage,
                            onValueChange = { feedbackMessage = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            placeholder = { Text(t("Karşılaştığınız engelleme gecikmesini veya önerinizi yazın..."), fontSize = 11.5.sp, color = colors.textMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accentGold,
                                unfocusedBorderColor = colors.borderCard,
                                focusedTextColor = colors.textTitle,
                                unfocusedTextColor = colors.textTitle
                            ),
                            shape = RoundedCornerShape(12.dp)
                        )

                        Text(t("Otomatik Teşhis Verisi:"), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surfaceInner)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = deviceInfo,
                                fontSize = 10.sp,
                                color = colors.textMuted,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 13.5.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = {
                            if (feedbackMessage.isNotBlank() && !isSending) {
                                isSending = true
                                scope.launch {
                                    val success = sendFeedbackViaFormSubmit(selectedCategory, feedbackMessage, deviceInfo)
                                    isSending = false
                                    if (success) {
                                        isSentSuccess = true
                                        onSuccess()
                                    } else {
                                        onError()
                                    }
                                }
                            }
                        },
                        enabled = feedbackMessage.isNotBlank() && !isSending,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentGold,
                            contentColor = Color.White,
                            disabledContainerColor = colors.surfaceInner,
                            disabledContentColor = colors.textMuted
                        )
                    ) {
                        if (isSending) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(t("Uygulama İçinden Gönder"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(colors: ThemeColors, label: String, isSelected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) colors.accentGold else colors.surfaceInner)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = t(label),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) Color.White else colors.textBody
        )
    }
}

// FormSubmit.co HTTP POST
private suspend fun sendFeedbackViaFormSubmit(category: String, message: String, deviceInfo: String): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val url = URL("https://formsubmit.co/ajax/ipekmuhammetemin@gmail.com")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Referer", "https://vsolken.com")
            conn.doOutput = true
            conn.connectTimeout = 12000
            conn.readTimeout = 12000

            val json = JSONObject().apply {
                put("category", category)
                put("message", message)
                put("device_info", deviceInfo)
                put("_subject", "[ShortBan Geri Bildirim] $category")
            }

            OutputStreamWriter(conn.outputStream).use { writer ->
                writer.write(json.toString())
                writer.flush()
            }

            val responseCode = conn.responseCode
            responseCode in 200..299
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

// 2. DETAYLI SIKÇA SORULAN SORULAR (ACCORDION)
@Composable
private fun InAppFaqDialog(colors: ThemeColors, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(560.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("Sıkça Sorulan Sorular"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                    TextButton(onClick = onDismiss) {
                        Text(t("Kapat"), color = colors.accentGold, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Güven bandı: Google Play Veri Güvenliği ilkeleri
                    PrivacyPrinciplesCard(colors)

                    // Soru 1: Erişilebilirlik izni
                    AccordionFaqItem(
                        colors = colors,
                        question = tl("Erişilebilirlik İzni (AccessibilityService) neden isteniyor ve ne işe yarıyor?", "Why is the Accessibility permission (AccessibilityService) required and what does it do?"),
                        answer = tl(
                            "ShortBan'ın tek işi Instagram Reels, YouTube Shorts ve TikTok gibi dikey kısa video ekranlarını tanıyıp sizi güvenli bir ekrana döndürmektir. Bu tespit yalnızca Android Erişilebilirlik Hizmeti ile yapılabilir.\n\n" +
                                "• Hizmet yalnızca ekrandaki arayüz öğelerinin türünü (ör. 'Reels oynatıcısı açık mı?') kontrol eder.\n" +
                                "• Ekran kaydı ALINMAZ, ekran görüntüsü ALINMAZ.\n" +
                                "• Klavye / tuş vuruşları DİNLENMEZ, yazdığınız hiçbir metin okunmaz.\n" +
                                "• Bankacılık, mesajlaşma veya başka uygulamalarla hiçbir şekilde etkileşime girilmez.\n" +
                                "• İzni dilediğiniz an Ayarlar > Erişilebilirlik menüsünden kapatabilirsiniz.",
                            "ShortBan has a single job: recognize vertical short-video screens such as Instagram Reels, YouTube Shorts and TikTok and return you to a safe screen. This detection is only possible through the Android Accessibility Service.\n\n" +
                                "• The service only checks the type of on-screen interface elements (e.g. 'Is the Reels player open?').\n" +
                                "• NO screen recording, NO screenshots.\n" +
                                "• Keystrokes are NOT monitored and nothing you type is read.\n" +
                                "• It never interacts with banking, messaging or any other apps.\n" +
                                "• You can turn the permission off at any time from Settings > Accessibility."
                        ),
                        initiallyExpanded = true
                    )

                    // Soru 2: Kişisel veriler
                    AccordionFaqItem(
                        colors = colors,
                        question = tl("Kişisel verilerim, mesajlarım veya şifrelerim okunuyor mu?", "Are my personal data, messages or passwords read?"),
                        answer = tl(
                            "Hayır. ShortBan hiçbir kişisel veri toplamaz.\n\n" +
                                "• Mesajlarınız, şifreleriniz, fotoğraflarınız, kişileriniz ve hesap bilgileriniz okunmaz.\n" +
                                "• Uygulamanın kendi sunucusu yoktur; hiçbir veri internete gönderilmez.\n" +
                                "• Reklam, analitik veya üçüncü taraf takip kütüphanesi bulunmaz.\n" +
                                "• Engelleme sayacı ve ayarlarınız yalnızca telefonunuzun yerel hafızasında saklanır ve uygulama silindiğinde tamamen kaldırılır.",
                            "No. ShortBan does not collect any personal data.\n\n" +
                                "• Your messages, passwords, photos, contacts and account details are never read.\n" +
                                "• The app has no server of its own; no data is ever sent over the internet.\n" +
                                "• There are no ads, analytics or third-party tracking libraries.\n" +
                                "• Your block counter and settings are stored only in your phone's local storage and are fully removed when the app is uninstalled."
                        )
                    )

                    // Soru 3: Pil ve arka plan
                    AccordionFaqItem(
                        colors = colors,
                        question = tl("Uygulama pil tüketir mi ve arka planda nasıl çalışır?", "Does the app drain the battery and how does it run in the background?"),
                        answer = tl(
                            "ShortBan sürekli çalışan bir arka plan işlemi veya konum/GPS kullanmaz. Yalnızca Instagram, YouTube veya TikTok ekranı değiştiğinde Android'in gönderdiği erişilebilirlik olaylarına tepki verir; bu nedenle pil tüketimi son derece düşüktür.\n\n" +
                                "Kesintisiz çalışma için:\n" +
                                "• Xiaomi / Redmi / POCO: Güvenlik sekmesinden 'Otomatik Başlatma'yı açın ve Pil Tasarrufu'nu 'Kısıtlama Yok' yapın.\n" +
                                "• Samsung: Ayarlar > Pil > Arka plan kullanım sınırları bölümünde ShortBan'ı 'Hiç uyumayan uygulamalar' listesine ekleyin.\n" +
                                "• Telefon yeniden başlatıldığında koruma otomatik olarak devreye girer.",
                            "ShortBan does not use a constantly running background process or location/GPS. It only reacts to accessibility events Android sends when an Instagram, YouTube or TikTok screen changes, so battery usage is extremely low.\n\n" +
                                "For uninterrupted protection:\n" +
                                "• Xiaomi / Redmi / POCO: enable 'Autostart' from the Security tab and set Battery Saver to 'No restrictions'.\n" +
                                "• Samsung: Settings > Battery > Background usage limits, add ShortBan to 'Never sleeping apps'.\n" +
                                "• Protection starts automatically after the phone restarts."
                        )
                    )

                    // Soru 4: Ebeveyn kilidi
                    AccordionFaqItem(
                        colors = colors,
                        question = tl("Ebeveyn Kilidi (PIN) nasıl çalışır ve unutulursa ne yapılır?", "How does the Parental Lock (PIN) work and what if I forget it?"),
                        answer = tl(
                            "Ebeveyn Kilidi açıkken korumayı kapatmak, kuralları değiştirmek, PIN'i değiştirmek veya kilidi kaldırmak için 4 haneli PIN gerekir. Ayrıca yalnızca ShortBan'ın kendi Uygulama Bilgisi / Erişilebilirlik sayfası ve 'ShortBan kaldırılsın mı?' onay penceresi korunur; telefonun diğer ayarları tamamen serbesttir.\n\n" +
                                "PIN, telefonunuzda şifrelenmiş (hash) olarak saklanır ve hiçbir yere gönderilmez. Unutursanız: önce uygulama içinden kilidi açamayacağınız için telefonu Güvenli Mod'da başlatıp Ayarlar > Uygulamalar > ShortBan > Depolama > Verileri Temizle adımıyla uygulamayı sıfırlayabilirsiniz.",
                            "While the Parental Lock is on, a 4-digit PIN is required to turn protection off, change rules, change the PIN or remove the lock. Only ShortBan's own App Info / Accessibility page and the 'Uninstall ShortBan?' confirmation dialog are protected; the rest of your phone's settings stay completely free.\n\n" +
                                "The PIN is stored hashed on your phone and is never sent anywhere. If you forget it, start the phone in Safe Mode and reset the app via Settings > Apps > ShortBan > Storage > Clear data."
                        )
                    )

                    // Soru 5: Gecikme
                    AccordionFaqItem(
                        colors = colors,
                        question = tl("Engelleme bazen gecikirse ne yapmalıyım?", "What should I do if blocking is sometimes delayed?"),
                        answer = tl(
                            "Telefon pil tasarrufu modundayken Android erişilebilirlik olaylarını geciktirebilir. Güvenlik sekmesinden pil kısıtlamasını kaldırmanız gecikmeyi ortadan kaldırır.",
                            "When the phone is in battery saver mode, Android may delay accessibility events. Removing the battery restriction from the Security tab eliminates the delay."
                        )
                    )
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold, contentColor = Color.White)
                ) {
                    Text(t("Anladım"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PrivacyPrinciplesCard(colors: ThemeColors) {
    val emerald = Color(0xFF059669)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(emerald.copy(alpha = 0.08f))
            .border(1.dp, emerald.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            tl("Verileriniz %100 Cihazınızda Kalır", "Your Data Stays 100% on Your Device"),
            fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = emerald
        )
        listOf(
            tl("✓ Sunucuya veri gönderilmez", "✓ No data is sent to any server"),
            tl("✓ Reklam ve reklam takibi yoktur", "✓ No ads and no ad tracking"),
            tl("✓ Erişilebilirlik servisi yalnızca kısa video tespiti için kullanılır", "✓ The accessibility service is used only for short-video detection"),
            tl("✓ Ekran kaydı veya tuş vuruşu dinlemesi yapılmaz", "✓ No screen recording or keystroke logging")
        ).forEach { line ->
            Text(line, fontSize = 11.5.sp, color = colors.textBody, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun AccordionFaqItem(
    colors: ThemeColors,
    question: String,
    answer: String,
    initiallyExpanded: Boolean = false
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val rotateAngle by animateFloatAsState(targetValue = if (expanded) 90f else 0f, label = "arrow_rot")

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = colors.surfaceInner),
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (expanded) colors.accentGold.copy(alpha = 0.5f) else colors.borderCard)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = question,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (expanded) colors.accentGold else colors.textTitle,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter = painterResource(id = R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(rotateAngle)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Text(
                    text = answer,
                    fontSize = 11.5.sp,
                    color = colors.textBody,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

// 3. KAPSAMLI UYGULAMA İÇİ KULLANIM REHBERİ (A13 RESTRICTED DAHİL)
@Composable
private fun InAppGuideDialog(colors: ThemeColors, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(540.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("Kullanım Rehberi"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                    TextButton(onClick = onDismiss) {
                        Text(t("Kapat"), color = colors.accentGold, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GuideStepItem(colors, "1", "Erişilebilirlik İznini Aktif Edin", "ShortBan'ın video arayüzlerini anında kapatabilmesi için sistem izni gerekir. Güvenlik sekmesinden izni açın.")
                    GuideStepItem(colors, "2", "Android 13+ Kısıtlı Ayarlar Adımı", "Eğer izin gri kalırsa: Telefon Ayarları > Uygulamalar > ShortBan > Sağ üst 3 nokta (⋮) > 'Kısıtlı Ayarlara İzin Ver' seçeneğine dokunun.")
                    GuideStepItem(colors, "3", "Platform Kalkanlarını Seçin", "Engelleme sekmesinden Instagram, YouTube veya TikTok için dilediğiniz kuralları bağımsızca açıp kapatın.")
                    GuideStepItem(colors, "4", "DM Tekil Video İzni", "Arkadaşlarınızdan mesajla gelen komik videoları izlemek isterseniz 'DM Tek-Video İzni'ni açık tutun; video bittiğinde kaydırma engellenir.")
                    GuideStepItem(colors, "5", "Geçici Mola & PIN Koruması", "Odaklanma molası vermek için ana ekrandaki 'Mola Ver' butonunu kullanın. Ayarlarınızın bozulmaması için PIN kilidi ekleyebilirsiniz.")
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold, contentColor = Color.White)
                ) {
                    Text(t("Anladım, Teşekkürler"), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GuideStepItem(colors: ThemeColors, num: String, title: String, desc: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surfaceInner)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(colors.accentGold),
            contentAlignment = Alignment.Center
        ) {
            Text(num, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0B101C))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(t(title), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
            Text(t(desc), fontSize = 11.sp, color = colors.textMuted, lineHeight = 15.sp)
        }
    }
}

// 4. GİZLİLİK POLİTİKASI DİYALOGU
@Composable
private fun InAppPrivacyPolicyDialog(colors: ThemeColors, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(500.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("Gizlilik Taahhüdü"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                    TextButton(onClick = onDismiss) {
                        Text(t("Kapat"), color = colors.accentGold, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceInner)
                        .padding(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrivacyPrinciplesCard(colors)
                        Text(tl("Sıfır Veri Toplama Politikası", "Zero Data Collection Policy"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                        Text(
                            tl(
                                "ShortBan, kullanıcı gizliliğini temel prensip olarak kabul eder. Uygulama, dikey kısa videoları (Reels, Shorts, TikTok) algılamak için yalnızca cihaz üzerinde AccessibilityService API kullanır.\n\n" +
                                    "1. Kişisel mesajlar, şifreler, ekran görüntüleri veya arama geçmişi ASLA okunmaz ve kaydedilmez.\n" +
                                    "2. Tüm algılama telefonun kendi belleğinde çevrimdışı gerçekleşir; hiçbir sunucuya veri iletilmez.\n" +
                                    "3. Reklam, analitik veya üçüncü taraf takip kodu yoktur; hiçbir veri satılmaz veya paylaşılmaz.\n" +
                                    "4. Ayarlar ve sayaçlar yalnızca cihazınızda saklanır; uygulama silindiğinde tamamen kaldırılır.\n" +
                                    "5. Erişilebilirlik izni yalnızca kısa video tespiti için kullanılır ve dilediğiniz an kapatılabilir.",
                                "ShortBan treats user privacy as a core principle. The app uses the AccessibilityService API on-device only, to detect vertical short videos (Reels, Shorts, TikTok).\n\n" +
                                    "1. Personal messages, passwords, screenshots or search history are NEVER read or stored.\n" +
                                    "2. All detection happens offline in your phone's memory; no data is sent to any server.\n" +
                                    "3. No ads, analytics or third-party tracking code; no data is ever sold or shared.\n" +
                                    "4. Settings and counters are stored only on your device and are fully removed when the app is uninstalled.\n" +
                                    "5. The accessibility permission is used only for short-video detection and can be turned off at any time."
                            ),
                            fontSize = 11.5.sp,
                            color = colors.textBody,
                            lineHeight = 16.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val url = tl("https://vsolken.com/gizlilik", "https://vsolken.com/privacy")
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold, contentColor = Color.White)
                ) {
                    Text(t("vsolken.com/gizlilik Sayfasını Aç"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// 5. HYPEROS ÖZEL ARKA PLAN REHBERİ
@Composable
private fun InAppHyperOsGuideDialog(
    colors: ThemeColors,
    onDismiss: () -> Unit,
    onOpenAutostart: () -> Unit,
    onOpenBattery: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(440.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(22.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("Xiaomi & HyperOS Rehberi"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                    TextButton(onClick = onDismiss) {
                        Text(t("Kapat"), color = colors.accentGold, fontWeight = FontWeight.Bold)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        t("HyperOS agresif arka plan temizliği uygular. Engellemenin kesintisiz sürmesi için şu 2 ayarı yapınız:"),
                        fontSize = 11.sp,
                        color = colors.textMuted,
                        lineHeight = 15.sp
                    )

                    OutlinedButton(
                        onClick = onOpenAutostart,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(t("1. Otomatik Başlatma Ayarını Aç"), fontSize = 11.5.sp, color = colors.accentGold)
                    }

                    OutlinedButton(
                        onClick = onOpenBattery,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(t("2. Pil Tasarrufu: 'Kısıtlama Yok'"), fontSize = 11.5.sp, color = colors.accentGold)
                    }

                    Text(
                        t("İpucu: Son Uygulamalar ekranında ShortBan kartını basılı tutup Kilit simgesine dokununuz."),
                        fontSize = 10.5.sp,
                        color = colors.textBody,
                        lineHeight = 14.sp
                    )
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold, contentColor = Color.White)
                ) {
                    Text(t("Tamamdır"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// 6. UYGULAMA DİLİ SEÇİCİ DİYALOGU
@Composable
private fun LanguagePickerDialog(
    colors: ThemeColors,
    onDismiss: () -> Unit,
    onSelectLanguage: (AppLanguage?) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(t("Uygulama Dilini Seçin"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)

                LanguageOptionRow("Sistem Varsayılanı", colors) { onSelectLanguage(null) }
                HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
                LanguageOptionRow("Türkçe (TR)", colors) { onSelectLanguage(AppLanguage.TR) }
                HorizontalDivider(color = colors.borderCard.copy(alpha = 0.6f))
                LanguageOptionRow("English (EN)", colors) { onSelectLanguage(AppLanguage.EN) }
            }
        }
    }
}

@Composable
private fun LanguageOptionRow(label: String, colors: ThemeColors, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(t(label), fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = colors.textTitle)
    }
}

// 7. GÖRÜNÜM / TEMA SEÇİCİ DİYALOGU (Sıra: Açık Tema (Önerilen) -> Karanlık Tema -> Sistem Varsayılanı)
@Composable
private fun ThemePickerDialog(
    colors: ThemeColors,
    currentTheme: AppThemeMode,
    onDismiss: () -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(t("Görünüm / Tema Tercihi"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)

                ThemeOptionRow("Açık Tema (Önerilen)", currentTheme == AppThemeMode.LIGHT, colors) { onSelectTheme(AppThemeMode.LIGHT) }
                ThemeOptionRow("Karanlık Tema", currentTheme == AppThemeMode.DARK, colors) { onSelectTheme(AppThemeMode.DARK) }
                ThemeOptionRow("Sistem Varsayılanı", currentTheme == AppThemeMode.SYSTEM, colors) { onSelectTheme(AppThemeMode.SYSTEM) }
            }
        }
    }
}

@Composable
private fun ThemeOptionRow(label: String, isSelected: Boolean, colors: ThemeColors, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = isSelected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = colors.accentGold)
        )
        Text(t(label), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = colors.textTitle)
    }
}

// 8. TILE BİLGİLENDİRME (ANDROİD 12 VE ALTI)
@Composable
private fun TileInstructionDialog(colors: ThemeColors, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            shape = RoundedCornerShape(20.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(tl("Hızlı Ayarlar Kutucuğu Ekleme", "Add the Quick Settings Tile"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textTitle)
                Text(
                    tl(
                        "Bildirim panelinden tek dokunuşla korumayı yönetmek için:\n\n" +
                            "1. Bildirim panelini ekranın üstünden iki kez aşağı çekin.\n" +
                            "2. Kalem / Düzenle (✏️) simgesine dokunun.\n" +
                            "3. Listede 'ShortBan' kutucuğunu bulun, basılı tutup yukarıdaki aktif alana sürükleyin.\n" +
                            "4. Kaydet / Bitti'ye dokunun.",
                        "To manage protection with a single tap from the notification panel:\n\n" +
                            "1. Pull down the notification panel twice from the top of the screen.\n" +
                            "2. Tap the pencil / Edit (✏️) icon.\n" +
                            "3. Find the 'ShortBan' tile, long-press it and drag it up into the active area.\n" +
                            "4. Tap Save / Done."
                    ),
                    fontSize = 11.5.sp,
                    color = colors.textBody,
                    lineHeight = 16.sp
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold, contentColor = Color.White)
                ) {
                    Text(t("Anladım"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =============================================================================
// GÜVENLİK PIN DOĞRULAMA DİYALOĞU
// =============================================================================
@Composable
private fun PinVerificationDialog(
    colors: ThemeColors,
    reason: String,
    onDismiss: () -> Unit,
    onVerify: (String) -> PinManager.VerifyResult,
    onSuccess: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceInner,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, colors.accentGold.copy(alpha = 0.5f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Kilit İkonu
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.accentGold.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_nav_lock),
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = t("Güvenlik PIN Doğrulaması"),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textTitle
                    )
                    Text(
                        text = t(reason),
                        fontSize = 11.5.sp,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.sp
                    )
                }

                // 4 Noktalı PIN Göstergesi
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 4) {
                        val isFilled = i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (isFilled) colors.accentGold else Color.Transparent)
                                .border(
                                    1.8.dp,
                                    if (isFilled) colors.accentGold else colors.borderCard,
                                    CircleShape
                                )
                        )
                    }
                }

                // Hata Mesajı
                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.statusDisabled,
                        textAlign = TextAlign.Center
                    )
                }

                // Nümerik Tuş Takımı
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("", "0", "DEL")
                    )

                    for (row in rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            for (key in row) {
                                if (key.isEmpty()) {
                                    Spacer(modifier = Modifier.size(52.dp))
                                } else if (key == "DEL") {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                if (enteredPin.isNotEmpty()) {
                                                    enteredPin = enteredPin.dropLast(1)
                                                    errorMessage = null
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_chevron_right),
                                            contentDescription = t("Sil"),
                                            tint = colors.textMuted,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .rotate(180f)
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceCard)
                                            .border(1.dp, colors.borderCard.copy(alpha = 0.5f), CircleShape)
                                            .clickable {
                                                if (enteredPin.length < 4) {
                                                    val newPin = enteredPin + key
                                                    enteredPin = newPin
                                                    errorMessage = null
                                                    if (newPin.length == 4) {
                                                        when (val res = onVerify(newPin)) {
                                                            is PinManager.VerifyResult.Success -> {
                                                                onSuccess()
                                                            }
                                                            is PinManager.VerifyResult.Wrong -> {
                                                                enteredPin = ""
                                                                errorMessage = tl("Hatalı PIN! Kalan hak: ${res.attemptsLeft}", "Wrong PIN! Attempts left: ${res.attemptsLeft}")
                                                            }
                                                            is PinManager.VerifyResult.LockedOut -> {
                                                                enteredPin = ""
                                                                val sec = (res.remainingMs / 1000).coerceAtLeast(1)
                                                                errorMessage = tl("Kilitlendi! Lütfen ${sec} sn bekleyin.", "Locked! Please wait ${sec} sec.")
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = key,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textTitle
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(t("Vazgeç"), fontSize = 12.5.sp, color = colors.textMuted)
                }
            }
        }
    }
}

// =============================================================================
// GÜVENLİK PIN KURULUM / DEĞİŞTİRME DİYALOĞU
// =============================================================================
@Composable
private fun PinSetupDialog(
    colors: ThemeColors,
    onDismiss: () -> Unit,
    onPinCreated: (String) -> Unit
) {
    var step by remember { mutableIntStateOf(1) } // 1: First enter, 2: Confirm
    var firstPin by remember { mutableStateOf("") }
    var currentPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceInner,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, colors.accentGold.copy(alpha = 0.5f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.accentGold.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_nav_lock),
                        contentDescription = null,
                        tint = colors.accentGold,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = t(if (step == 1) "Yeni PIN Belirleyin" else "PIN Kodunu Onaylayın"),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textTitle
                    )
                    Text(
                        text = t(if (step == 1) "4 haneli bir güvenlik PIN kodu oluşturun." else "Doğrulamak için aynı PIN kodunu tekrar girin."),
                        fontSize = 11.5.sp,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center
                    )
                }

                // 4 Noktalı PIN Göstergesi
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 4) {
                        val isFilled = i < currentPin.length
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (isFilled) colors.accentGold else Color.Transparent)
                                .border(
                                    1.8.dp,
                                    if (isFilled) colors.accentGold else colors.borderCard,
                                    CircleShape
                                )
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.statusDisabled,
                        textAlign = TextAlign.Center
                    )
                }

                // Nümerik Tuş Takımı
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("", "0", "DEL")
                    )

                    for (row in rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            for (key in row) {
                                if (key.isEmpty()) {
                                    Spacer(modifier = Modifier.size(52.dp))
                                } else if (key == "DEL") {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                if (currentPin.isNotEmpty()) {
                                                    currentPin = currentPin.dropLast(1)
                                                    errorMessage = null
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_chevron_right),
                                            contentDescription = t("Sil"),
                                            tint = colors.textMuted,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .rotate(180f)
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(colors.surfaceCard)
                                            .border(1.dp, colors.borderCard.copy(alpha = 0.5f), CircleShape)
                                            .clickable {
                                                if (currentPin.length < 4) {
                                                    val newPin = currentPin + key
                                                    currentPin = newPin
                                                    errorMessage = null
                                                    if (newPin.length == 4) {
                                                        if (step == 1) {
                                                            firstPin = newPin
                                                            currentPin = ""
                                                            step = 2
                                                        } else {
                                                            if (newPin == firstPin) {
                                                                onPinCreated(newPin)
                                                            } else {
                                                                errorMessage = t("PIN kodları eşleşmedi! Baştan deneyin.")
                                                                currentPin = ""
                                                                firstPin = ""
                                                                step = 1
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = key,
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textTitle
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(t("Vazgeç"), fontSize = 12.5.sp, color = colors.textMuted)
                }
            }
        }
    }
}

// =============================================================================
// HAKKINDA / SÜRÜM BİLGİSİ DİYALOĞU (LOGO İLE)
// =============================================================================
@Composable
private fun InAppAboutDialog(colors: ThemeColors, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceInner,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, colors.borderCard),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Logo
                Image(
                    painter = painterResource(id = R.drawable.shortban_logo),
                    contentDescription = "ShortBan Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(100.dp)
                        .clip(RoundedCornerShape(20.dp))
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "ShortBan",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textTitle
                    )
                    Text(
                        text = t("Sürüm 1.1 (Build 39)"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.accentGold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceCard,
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderCard)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = t("• 0-Saniye Instagram, YouTube & TikTok Kalkanı\n• Donanım Seviyesi Xiaomi HyperOS Optimizasyonu\n• PBKDF2 Kriptolu PIN Kilidi & Dış Müdahale Engeli\n• Tam Çevrimdışı & Yerel Gizlilik (Zero Data)"),
                            fontSize = 11.sp,
                            color = colors.textMuted,
                            lineHeight = 16.sp
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(t("Tamam"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

// =============================================================================
// UYGULAMA AÇILIŞ EBEVEYN KİLİT EKRANI (FULL-SCREEN APP LAUNCH GATE)
// =============================================================================
@Composable
private fun AppLaunchLockScreen(
    colors: ThemeColors,
    onVerify: (String) -> PinManager.VerifyResult,
    onSuccess: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = colors.bg
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            // Üst Başlık & Logo
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val logoRes = if (colors.bg == Color(0xFFF8FAFC)) R.drawable.shortban_logo_light else R.drawable.shortban_logo_dark
                Image(
                    painter = painterResource(id = logoRes),
                    contentDescription = "ShortBan Logo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SHORT",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        color = colors.textTitle
                    )
                    Text(
                        text = "BAN",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                        color = colors.accentGold
                    )
                }

                Text(
                    text = t("Ebeveyn & Güvenlik Kilidi"),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textTitle
                )

                Text(
                    text = t("Uygulama ayarlarını korumak için\n4 haneli PIN kodunuzu girin"),
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
            }

            // 4 Noktalı PIN Göstergesi & Hata Mesajı
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (i in 0 until 4) {
                        val isFilled = i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (isFilled) colors.accentGold else Color.Transparent)
                                .border(
                                    2.dp,
                                    if (isFilled) colors.accentGold else colors.borderCard,
                                    CircleShape
                                )
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.statusDisabled,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // Nümerik Tuş Takımı
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("", "0", "DEL")
                )

                for (row in rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (key in row) {
                            if (key.isEmpty()) {
                                Spacer(modifier = Modifier.size(60.dp))
                            } else if (key == "DEL") {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (enteredPin.isNotEmpty()) {
                                                enteredPin = enteredPin.dropLast(1)
                                                errorMessage = null
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_chevron_right),
                                        contentDescription = t("Sil"),
                                        tint = colors.textMuted,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .rotate(180f)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceCard)
                                        .border(1.dp, colors.borderCard.copy(alpha = 0.6f), CircleShape)
                                        .clickable {
                                            if (enteredPin.length < 4) {
                                                val newPin = enteredPin + key
                                                enteredPin = newPin
                                                errorMessage = null
                                                if (newPin.length == 4) {
                                                    when (val res = onVerify(newPin)) {
                                                        is PinManager.VerifyResult.Success -> {
                                                            onSuccess()
                                                        }
                                                        is PinManager.VerifyResult.Wrong -> {
                                                            enteredPin = ""
                                                            errorMessage = tl("Hatalı PIN! Kalan deneme hakkı: ${res.attemptsLeft}", "Wrong PIN! Attempts left: ${res.attemptsLeft}")
                                                        }
                                                        is PinManager.VerifyResult.LockedOut -> {
                                                            enteredPin = ""
                                                            val sec = (res.remainingMs / 1000).coerceAtLeast(1)
                                                            errorMessage = tl("Çok fazla hatalı giriş! ${sec} sn bekleyin.", "Too many attempts! Wait ${sec} sec.")
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = key,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textTitle
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

