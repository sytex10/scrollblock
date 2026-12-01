package com.example.scrollblock.ui.onboarding

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scrollblock.R
import com.example.scrollblock.i18n.tl

// ShortBan Revision 5 Light Theme Color Palette
private val BgColor = Color(0xFFF8FAFC)
private val CardBg = Color(0xFFFFFFFF)
private val InnerBg = Color(0xFFF1F5F9)
private val BorderColor = Color(0xFFE2E8F0)
private val AccentEmerald = Color(0xFF059669)
private val TextTitle = Color(0xFF0F172A)
private val TextBody = Color(0xFF334155)
private val TextMuted = Color(0xFF64748B)
private val ActiveGreen = Color(0xFF10B981)

@Composable
fun OnboardingConsentScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Butonun aktif olması için metin kutusunun en aşağıya kaydırılmış olması ZORUNLUDUR!
    val isScrolledToBottom by remember {
        derivedStateOf {
            !scrollState.canScrollForward || scrollState.value >= (scrollState.maxValue - 20)
        }
    }

    val buttonBgColor by animateColorAsState(
        targetValue = if (isScrolledToBottom) AccentEmerald else Color(0xFFE2E8F0),
        label = "button_color"
    )

    val buttonTextColor by animateColorAsState(
        targetValue = if (isScrolledToBottom) Color.White else Color(0xFF94A3B8),
        label = "button_text_color"
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = BgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Üst Başlık & Logo
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.shortban_logo_light),
                        contentDescription = "ShortBan Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Short",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TextTitle,
                            letterSpacing = (-0.5).sp
                        )
                        Text(
                            text = "Ban",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = AccentEmerald,
                            letterSpacing = (-0.5).sp
                        )
                    }
                }

                Text(
                    text = tl("Gizlilik ve Erişilebilirlik Onayı", "Privacy & Accessibility Consent"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextTitle
                )

                Text(
                    text = tl(
                        "Lütfen devam etmeden önce hizmetin amacını ve gizlilik taahhüdümüzü okuyunuz.",
                        "Please read the purpose of the service and our privacy commitment before continuing."
                    ),
                    fontSize = 12.sp,
                    color = TextMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Zorunlu Kaydırmalı Metin Alanı
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardBg)
                    .border(1.dp, BorderColor, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Bölüm 1: Erişilebilirlik Amacı
                    ConsentSectionCard(
                        iconRes = R.drawable.ic_accessibility_service,
                        title = tl(
                            "1. Erişilebilirlik Hizmetinin (Accessibility) Amacı",
                            "1. Purpose of the Accessibility Service"
                        ),
                        content = tl(
                            "ShortBan, kullanıcıların dikkatini dağıtan ve aşırı zaman kaybına yol açan Instagram Reels, YouTube Shorts ve TikTok gibi dikey kısa video arayüzlerini algılayıp kapatmak amacıyla Android Erişilebilirlik Hizmeti (AccessibilityService API) kullanır.\n\n" +
                                "Bu hizmet yalnızca ve sadece ekranda beliren video akış pencerelerini saptamak ve kullanıcıyı güvenli önceki ekrana geri yönlendirmek (GLOBAL_ACTION_BACK) için çalıştırılır.",
                            "ShortBan uses the Android Accessibility Service (AccessibilityService API) to detect and close distracting vertical short-video interfaces such as Instagram Reels, YouTube Shorts, and TikTok.\n\n" +
                                "This service is used strictly and exclusively to recognize short-video feeds on screen and return you to a safe screen."
                        )
                    )

                    // Bölüm 2: Sıfır Veri Toplama
                    ConsentSectionCard(
                        iconRes = R.drawable.ic_privacy_policy,
                        title = tl(
                            "2. Sıfır Veri Toplama ve %100 Cihaz İçi Çalışma",
                            "2. Zero Data Collection & 100% On-Device"
                        ),
                        content = tl(
                            "• Şifreleriniz, kişisel yazışmalarınız, fotoğraflarınız veya hesap bilgileriniz KESİNLİKLE okunmaz ve taranmaz.\n" +
                                "• Hiçbir ekran görüntüsü alınmaz, ses kaydedilmez veya analiz edilmez.\n" +
                                "• Tüm engelleme ve algılama kuralları internete bağlanmadan, telefonunuzun kendi yerel belleğinde çevrimdışı işlenir.\n" +
                                "• Cihazınızdan dışarıya hiçbir kullanıcı verisi aktarılmaz veya sunuculara iletilmez.",
                            "• Your passwords, private messages, photos, or account details are NEVER read or scanned.\n" +
                                "• No screenshots are captured and no audio is recorded or analyzed.\n" +
                                "• All detection and blocking runs 100% offline in your device's local memory.\n" +
                                "• Zero user data is ever sent to any external server."
                        )
                    )

                    // Bölüm 3: Kullanıcı Kontrolü
                    ConsentSectionCard(
                        iconRes = R.drawable.ic_nav_lock,
                        title = tl(
                            "3. Tam Kullanıcı Kontrolü ve İstisnalar",
                            "3. Full User Control & Exceptions"
                        ),
                        content = tl(
                            "• İstediğiniz platformu (Instagram, YouTube, TikTok) dilediğiniz an tek dokunuşla açıp kapatabilirsiniz.\n" +
                                "• DM üzerinden arkadaşlarından gelen tekil videoları izleyebilmeniz için 'DM İzni' seçeneği sunulmaktadır.\n" +
                                "• İhtiyaç duyduğunuzda 'Geçici Mola' özelliğini kullanarak engellemeyi belirli bir süre duraklatabilirsiniz.\n" +
                                "• Hizmeti istediğiniz an Android Sistem Ayarları > Erişilebilirlik menüsünden tamamen kapatabilirsiniz.",
                            "• Enable or disable any platform (Instagram, YouTube, TikTok) anytime with one tap.\n" +
                                "• Use the 'DM Video Permission' toggle to allow watching a single video sent by a friend.\n" +
                                "• Use 'Temporary Break' whenever you want to pause blocking for a short period.\n" +
                                "• You can disable the service anytime from Android Settings > Accessibility."
                        )
                    )

                    // Bölüm 4: Resmi Sözleşme
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(InnerBg)
                            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tl("Resmi Gizlilik Sözleşmesi", "Official Privacy Policy"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextTitle
                        )
                        Text(
                            text = tl(
                                "Ayrıntılı şartlar ve taahhütlerimiz için resmi sayfamızı inceleyebilirsiniz: vsolken.com/gizlilik",
                                "For detailed terms and commitments, visit our official page: vsolken.com/privacy"
                            ),
                            fontSize = 11.5.sp,
                            color = TextMuted,
                            lineHeight = 16.sp
                        )
                        OutlinedButton(
                            onClick = {
                                val url = tl("https://vsolken.com/gizlilik", "https://vsolken.com/privacy")
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                context.startActivity(intent)
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(tl("Web Sayfasını Aç", "Open Web Page"), fontSize = 11.sp, color = AccentEmerald)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = tl("— Metnin Sonu —", "— End of Notice —"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ActiveGreen,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 3. Alt Onay Butonu ve Kaydırma Uyarısı
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedVisibility(
                    visible = !isScrolledToBottom,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Text(
                        text = tl(
                            "Lütfen aşağıdaki Erişilebilirlik ve Gizlilik bilgilendirmesini sonuna kadar okuyun",
                            "Please scroll to the end of the Accessibility & Privacy notice"
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccentEmerald,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = {
                        if (isScrolledToBottom) {
                            onComplete()
                        }
                    },
                    enabled = isScrolledToBottom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = buttonBgColor,
                        contentColor = buttonTextColor,
                        disabledContainerColor = Color(0xFFE2E8F0),
                        disabledContentColor = Color(0xFF94A3B8)
                    )
                ) {
                    Text(
                        text = tl("Okudum, Anladım ve Onaylıyorum", "I Read, Understood & Accept"),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsentSectionCard(
    iconRes: Int,
    title: String,
    content: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(InnerBg)
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = AccentEmerald,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = TextTitle
            )
        }

        Text(
            text = content,
            fontSize = 12.sp,
            color = TextBody,
            lineHeight = 17.sp
        )
    }
}
