#!/usr/bin/env bash
# TDLib multi-ABI (armeabi-v7a & arm64-v8a) sekarang otomatis diunduh oleh Gradle
# lewat Maven Central (io.github.tdlib-android:core:0.1.7).
# Gunakan -PNEXORA_ABI=armeabi-v7a | arm64-v8a | universal saat build APK.
set -euo pipefail
cd "$(dirname "$0")/.."
rm -f app/libs/classes3.jar app/src/main/jniLibs/arm64-v8a/libtdjni.so
echo "TDLib multi-ABI (v7a + v8a) aktif via Gradle Maven Central."
echo "Contoh build:"
echo "  ./gradlew assembleRelease -PNEXORA_ABI=armeabi-v7a   # khusus v7a"
echo "  ./gradlew assembleRelease -PNEXORA_ABI=arm64-v8a     # khusus v8a"
echo "  ./gradlew assembleRelease -PNEXORA_ABI=universal     # gabungan v7a + v8a"
