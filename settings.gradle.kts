pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "KairosXC"
include(":app")
// 3.6.4: decodifica audio FFmpeg (AC-3, E-AC-3, DTS, MP2…) come MirkoTeam. Il modulo c'è solo se la compilazione ha preparato
// FFmpeg (.github/scripts/ffmpeg.sh, in ext/): senza, l'app si compila come prima, senza FFmpeg
if (file("ext/media/libraries/decoder_ffmpeg/src/main/jni/ffmpeg/android-libs").exists()) include(":ffmpeg")
