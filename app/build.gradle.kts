plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }
val keystore = env("KS_PATH")?.let { file(it) }?.takeIf { it.exists() }
// pannello Kairos (lo stesso di KAIROS TV): la variabile KAIROS_SERVER_URL del repository lo indica. Dicembre 2026: il valore
// predefinito è il dominio «per le app» del pannello (APP_HOSTS del Worker: solo /api/player/…), senza nomi di persone dentro il
// codice distribuito. Se la variabile manca si usa questo.
val serverUrl = (env("KAIROS_SERVER_URL") ?: "https://api.store-k.download").trimEnd('/').replace("\"", "")
// indirizzi PRECEDENTI del pannello (variabile KAIROS_SERVER_URL_OLD, separati da virgola, vuota di serie): l'app li prova se
// quello principale non risponde, così le TV già installate (che non hanno mai ricevuto «serverUrl») restano collegate dopo
// l'aggiornamento. Mai scritti nel codice: solo nella variabile del repository.
val serverUrlOld = (env("KAIROS_SERVER_URL_OLD") ?: "").replace("\"", "").split(',').map { it.trim().trimEnd('/') }.filter { it.startsWith("https://") }
// domini da cui l'app accetta uno spostamento del pannello («serverUrl» nello stato): variabile KAIROS_PANEL_HOSTS (nomi
// separati da virgola, valgono anche i sottodomini); di serie i domini degli indirizzi qui sopra. Vedi PanelHosts.kt
fun hostOf(u: String): String = u.removePrefix("https://").substringBefore('/').substringBefore(':').lowercase()
val panelHosts = ((env("KAIROS_PANEL_HOSTS") ?: "").replace("\"", "").split(',').map { it.trim().lowercase() } + listOf(serverUrl).plus(serverUrlOld).map { hostOf(it) })
    .filter { it.isNotEmpty() }.distinct().joinToString(",")
// download e aggiornamenti solo dal dominio dei download, niente pannello né GitHub (vedi UpdFeed.kt): l'app chiede
// <DL_BASE>/get/xc.json; la variabile KAIROS_DL_BASE del repository, se c'è, lo sostituisce
val dlBase = (env("KAIROS_DL_BASE") ?: "https://store-k.download").trimEnd('/').replace("\"", "")
// secondo dominio dei download, di riserva (variabile KAIROS_DL_BASE2, vuota finché non c'è): oltre ai domini che il
// pannello annuncia nei file degli aggiornamenti («mirrors», che l'app ricorda)
val dlBase2 = (env("KAIROS_DL_BASE2") ?: "").trimEnd('/').replace("\"", "")

android {
    namespace = "com.kairos.xc"
    compileSdk = 35

    defaultConfig {
        // app separata da Kairos Pro e Kairos Lite: si installa accanto, con aggiornamenti suoi
        applicationId = env("XC_APP_ID") ?: "com.kairos.xc"
        // 22 = Android 5.1: Fire TV Stick di 1ª e 2ª generazione (Fire OS 5) comprese
        minSdk = 22
        targetSdk = 35
        versionCode = env("VERSION_CODE")?.toInt() ?: 2
        versionName = env("VERSION_NAME") ?: "1.0.1"
        resValue("string", "app_name", env("XC_APP_NAME") ?: "Kairos XC")
        // compilazione di prova (non una release): le novità ancora spente per tutti qui si vedono da sole
        buildConfigField("boolean", "PROVA", if (env("IS_RELEASE").isNullOrEmpty()) "true" else "false")
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        buildConfigField("String", "SERVER_URL_OLD", "\"${serverUrlOld.joinToString(",")}\"")
        buildConfigField("String", "PANEL_HOSTS", "\"$panelHosts\"")
        buildConfigField("String", "DL_BASE", "\"$dlBase\"")
        buildConfigField("String", "DL_BASE2", "\"$dlBase2\"")
        // Fire TV / Android TV / telefoni sono ARM: niente x86, APK più piccolo
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
        // testi dell'app solo in italiano (sono nel codice): delle librerie restano le risorse predefinite e quelle italiane,
        // via le traduzioni in altre 70 lingue (risorse dell'APK più leggere)
        resourceConfigurations += setOf("it")
    }

    signingConfigs {
        create("release") {
            if (keystore != null) {
                storeFile = keystore
                storePassword = env("KS_PASS")
                keyAlias = env("KEY_ALIAS")
                keyPassword = env("KEY_PASS")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystore != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // la libreria WireGuard usa java.time / Optional / stream: servono anche su Android 5-7
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    // 3.6.4: FFmpeg per l'audio che la chiavetta non sa leggere (vedi settings.gradle.kts)
    if (rootProject.findProject(":ffmpeg") != null) implementation(project(":ffmpeg"))
    // poche librerie, tutte compatibili con Android 5.1
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    // 3.6.1: video diretto al server con il DNS cifrato (DirectDoh), senza passare dal ponte locale: OkHttp con il suo Dns
    implementation("androidx.media3:media3-datasource-okhttp:1.4.1")
    implementation("org.videolan.android:libvlc-all:3.6.0")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    // avvio più rapido: Android compila subito le parti usate all'apertura (regole in src/main/baseline-prof.txt)
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")
    // 1.0.20250531 = ultima con minSdk 21 (stesso motore wireguard-go della versione successiva)
    implementation("com.wireguard.android:tunnel:1.0.20250531")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    // prove JVM (app/src/test): solo per le prove, non finisce nell'APK
    testImplementation("junit:junit:4.13.2")
    // JSON e lettore XML veri per le prove della guida XMLTV e dei trailer (nell'app li dà Android)
    testImplementation("org.json:json:20231013")
    testImplementation("net.sf.kxml:kxml2:2.3.0")
}

// prove JVM nella CI: in caso di errore il registro mostra quale prova e perché
tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
