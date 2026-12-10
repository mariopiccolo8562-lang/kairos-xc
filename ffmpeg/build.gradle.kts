// Modulo FFmpeg di Media3 1.4.1 (stessa versione di ExoPlayer della XC), compilato dai sorgenti ufficiali di androidx/media
// scaricati in ext/media da .github/scripts/ffmpeg.sh. FFmpeg è LGPL 2.1 (solo decoder audio, senza parti GPL)
plugins { id("com.android.library") }

val mod = rootProject.file("ext/media/libraries/decoder_ffmpeg")

android {
    namespace = "androidx.media3.decoder.ffmpeg"
    compileSdk = 35
    // stesso NDK usato per compilare FFmpeg (cartella …/ndk/<versione>)
    System.getenv("FFMPEG_NDK")?.let { ndkPath = it; ndkVersion = File(it).name }
    defaultConfig {
        minSdk = 22
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
        consumerProguardFiles(File(mod, "proguard-rules.txt"))
    }
    sourceSets["main"].java.srcDir(File(mod, "src/main/java"))
    sourceSets["main"].manifest.srcFile(File(mod, "src/main/AndroidManifest.xml"))
    externalNativeBuild { cmake { path = File(mod, "src/main/jni/CMakeLists.txt"); version = "3.22.1" } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies {
    implementation("androidx.media3:media3-decoder:1.4.1")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.annotation:annotation:1.8.2")
    compileOnly("org.checkerframework:checker-qual:3.42.0")
    compileOnly("org.jetbrains.kotlin:kotlin-annotations-jvm:1.9.0")
}
