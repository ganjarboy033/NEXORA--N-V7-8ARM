plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nexoracloud.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.nexoracloud.app.rkovui"
        minSdk = 26
        targetSdk = 35
        versionCode = 30
        versionName = "30.0.0"
        // Pangkas bahasa library pihak ketiga yang tidak dipakai (hemat ukuran APK)
        resourceConfigurations += listOf("id", "in", "en")
        // Pilihan ABI via gradle.properties / -PNEXORA_ABI=armeabi-v7a | arm64-v8a | universal
        val requestedAbi = (providers.gradleProperty("NEXORA_ABI").orNull ?: "universal")
            .trim()
            .lowercase()
        val resolvedAbis = when (requestedAbi) {
            "v7a", "armeabi-v7a" -> listOf("armeabi-v7a")
            "v8a", "arm64-v8a" -> listOf("arm64-v8a")
            "universal", "both", "all" -> listOf("armeabi-v7a", "arm64-v8a")
            else -> requestedAbi.split(',')
                .map { it.trim() }
                .filter { it in setOf("armeabi-v7a", "arm64-v8a") }
                .ifEmpty { listOf("armeabi-v7a", "arm64-v8a") }
        }
        val resolvedAbiLabel = if (resolvedAbis.size > 1) {
            "universal (${resolvedAbis.joinToString(" + ")})"
        } else {
            resolvedAbis.first()
        }
        ndk { abiFilters += resolvedAbis }
        buildConfigField("String", "NEXORA_ABI", "\"$resolvedAbiLabel\"")
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            // R8 + shrinkResources aktif dengan keep rules aman di proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/DEPENDENCIES",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/*.version",
                "META-INF/proguard/*",
                "DebugProbesKt.bin",
                "kotlin-tooling-metadata.json",
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // Tidak ada @Preview di proyek — dinonaktifkan untuk mengecilkan ukuran APK debug
    // debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("com.google.android.material:material:1.12.0") // tema XML Material3 saja

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.zxing:core:3.5.3") // render QR login Telegram
    implementation("androidx.work:work-runtime-ktx:2.10.0") // auto-backup terjadwal
    implementation("androidx.media3:media3-exoplayer:1.5.0") // pratinjau video/audio
    implementation("androidx.media3:media3-ui:1.5.0")
    implementation("com.google.android.gms:play-services-auth:21.3.0") // Google Account Picker & AuthorizationClient
    implementation("androidx.browser:browser:1.8.0") // Chrome Custom Tabs fallback OAuth 2.0 PKCE
    implementation("com.squareup.okhttp3:okhttp:4.12.0") // WebDAV (PROPFIND/MKCOL/PUT/DELETE) & S3/Dropbox HTTP
    implementation("commons-net:commons-net:3.11.1") // FTP & FTPS native client
    implementation("com.github.mwiede:jsch:0.2.21") // SFTP native client (modern key algorithms)
    implementation("com.google.mlkit:image-labeling:17.0.9") // Smart Gallery: deteksi objek offline
    implementation("com.google.mlkit:face-detection:16.1.7") // Smart Gallery: deteksi & grup wajah offline
    implementation("com.google.mlkit:text-recognition:16.0.1") // Smart Gallery & Smart Exclusion: OCR teks offline
    implementation("com.google.mlkit:barcode-scanning:17.3.0") // Nexora Engine: deteksi QR / barcode offline
    implementation("androidx.exifinterface:exifinterface:1.4.2") // Ekstraksi koordinat GPS & tanggal EXIF foto
    implementation("androidx.documentfile:documentfile:1.0.1") // Dukungan SD Card, USB OTG & folder unduhan SAF

    // TDLib multi-ABI (armeabi-v7a & arm64-v8a) via Maven Central
    implementation("io.github.tdlib-android:core:0.1.7")
}

