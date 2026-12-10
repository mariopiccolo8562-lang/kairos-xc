#!/usr/bin/env bash
# 3.6.4 (11 dicembre 2026, il titolare: «non possiamo mettere ffmpeg?»): prepara il modulo FFmpeg di Media3 1.4.1 con i soli
# decoder audio che le chiavette spesso non hanno (AC-3, E-AC-3, DTS, TrueHD, MP2, MP3, AAC, Vorbis, Opus, FLAC, ALAC, PCM).
# Sorgenti ufficiali: androidx/media (tag 1.4.1) e FFmpeg release/6.0, come nel README del modulo. LGPL 2.1, niente --enable-gpl.
set -euo pipefail
NDK="${FFMPEG_NDK:?manca FFMPEG_NDK}"
ROOT="$(pwd)/ext"; mkdir -p "$ROOT"
[ -d "$ROOT/media" ] || git clone --depth 1 --branch 1.4.1 https://github.com/androidx/media.git "$ROOT/media"
MOD="$ROOT/media/libraries/decoder_ffmpeg/src/main"
[ -d "$MOD/jni/ffmpeg" ] || git clone --depth 1 --branch release/6.0 https://git.ffmpeg.org/ffmpeg.git "$MOD/jni/ffmpeg"
# solo le due architetture della XC
sed -i 's/^for abi in .*/for abi in armeabi-v7a arm64-v8a; do/' "$MOD/jni/build_ffmpeg.sh" || true
cd "$MOD/jni"
./build_ffmpeg.sh "$MOD" "$NDK" linux-x86_64 21 ac3 eac3 dca truehd mlp mp2 mp3 aac vorbis opus flac alac pcm_mulaw pcm_alaw
ls -la "$MOD/jni/ffmpeg/android-libs"
