# WireGuard: GoBackend usa metodi nativi (JNI) e il VpnService dichiarato nel manifest della libreria
-keep class com.wireguard.** { *; }
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule { <init>(...); }
-dontwarn com.bumptech.glide.**

# App bloccata (Watchdog, 23 novembre 2026): file e riga nelle chiamate mandate al pannello
-keepattributes SourceFile,LineNumberTable

# VLC (4.1.19, 19 dicembre 2026): libvlcjni cerca per nome queste classi (IMedia$Track, MediaPlayer$Title, Dialog…). Senza questa regola la
# compattazione le toglieva: con il lettore VLC la libreria non si caricava, l'app moriva e Android la riapriva all'infinito (schermo nero)
-keep class org.videolan.** { *; }
-dontwarn org.videolan.**
