# ShortBan ProGuard / R8 Kuralları
# Google Play DEX Code Optimization & R8 Full Mode

# 1. Android Manifest Giriş Noktaları (Sistem Tarafından Reflection ile Başlatılanlar)
-keep public class com.example.scrollblock.MainActivity {
    public <init>();
}

-keep public class com.example.scrollblock.service.ScrollBlockAccessibilityService {
    public <init>();
    public static *** get*();
    public static *** is*();
    public static void clearOverlays();
}

-keep public class com.example.scrollblock.service.ShortBanTileService {
    public <init>();
    public static void syncTile(android.content.Context);
}

# 2. Erişilebilirlik Yardımcı Metotları & Node İşlemleri
-keepclassmembers class com.example.scrollblock.detector.NodeUtils {
    public static *** *(...);
}

# 3. Kotlin Metadata ve Hata Ayıklama Bilgileri
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 4. Compose Optimizasyonu (Kullanılmayan Compose kodlarını buda)
-dontwarn androidx.compose.**

# 5. Ana Ekran Widget'ları & BroadcastReceiver Koruması
-keep public class * extends android.appwidget.AppWidgetProvider {
    public <init>();
    public void onUpdate(...);
    public void onReceive(...);
}
-keep public class * extends android.content.BroadcastReceiver {
    public <init>();
    public void onReceive(...);
}

# 6. Kotlin Coroutines & Serialization Koruması
-keepclassmembers class * {
    kotlinx.coroutines.flow.StateFlow *;
    kotlinx.coroutines.flow.MutableStateFlow *;
}
-dontwarn kotlinx.coroutines.**
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# 7. Tüm Detector, Guard, Preferences ve Helper sınıflarını R8'den tam koru
-keep class com.example.scrollblock.detectors.** { *; }
-keep class com.example.scrollblock.detector.** { *; }
-keep class com.example.scrollblock.preferences.** { *; }
-keep class com.example.scrollblock.security.** { *; }
-keep class com.example.scrollblock.overlay.** { *; }
-keep class com.example.scrollblock.i18n.** { *; }
-keep class com.shortban.app.** { *; }
