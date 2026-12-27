package com.nexoracloud.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import com.nexoracloud.app.ui.orbit.CosmicOrbitConfig
import com.nexoracloud.app.ui.theme.MotionLevel

/** Preset Mode Performa Nexora Cloud. */
enum class PerformancePreset(
    val id: String,
    val label: String,
    val tagline: String,
) {
    LITE(
        id = "lite",
        label = "Lite",
        tagline = "Paling ringan; matikan animasi, blur & efek berat",
    ),
    STANDARD(
        id = "standard",
        label = "Standar",
        tagline = "Seimbang antara tampilan bersih dan kecepatan",
    ),
    EXTRA(
        id = "extra",
        label = "Ekstra",
        tagline = "Efek visual halus dengan tetap hemat daya",
    ),
    PREMIUM(
        id = "premium",
        label = "Premium",
        tagline = "Semua efek, blur, animasi & detail maksimal",
    ),
    CUSTOM(
        id = "custom",
        label = "Kustom",
        tagline = "Diatur manual melalui sakelar di bawah",
    ),
    ;

    fun toConfig(): PerformanceConfig = when (this) {
        LITE -> PerformanceConfig(
            animatedMeshBg = false,
            glassEffects = false,
            backgroundBlur = false,
            screenTransitions = false,
            staggerAnimations = false,
            springInteractions = false,
            themeColorAnimation = false,
            thumbFadeAnimation = false,
            highResGridThumbs = false,
            highFilterQuality = false,
            autoMagicBytesOnScroll = false,
            autoSmartIndexing = false,
            cosmicOrbitFullFx = false,
            flipToLockSensor = false,
        )
        STANDARD -> PerformanceConfig(
            animatedMeshBg = false,
            glassEffects = true,
            backgroundBlur = false,
            screenTransitions = true,
            staggerAnimations = false,
            springInteractions = true,
            themeColorAnimation = false,
            thumbFadeAnimation = true,
            highResGridThumbs = false,
            highFilterQuality = false,
            autoMagicBytesOnScroll = true,
            autoSmartIndexing = true,
            cosmicOrbitFullFx = false,
            flipToLockSensor = true,
        )
        EXTRA -> PerformanceConfig(
            animatedMeshBg = false,
            glassEffects = true,
            backgroundBlur = false,
            screenTransitions = true,
            staggerAnimations = false,
            springInteractions = true,
            themeColorAnimation = true,
            thumbFadeAnimation = true,
            highResGridThumbs = true,
            highFilterQuality = true,
            autoMagicBytesOnScroll = true,
            autoSmartIndexing = true,
            cosmicOrbitFullFx = true,
            flipToLockSensor = true,
        )
        PREMIUM, CUSTOM -> PerformanceConfig(
            animatedMeshBg = true,
            glassEffects = true,
            backgroundBlur = true,
            screenTransitions = true,
            staggerAnimations = true,
            springInteractions = true,
            themeColorAnimation = true,
            thumbFadeAnimation = true,
            highResGridThumbs = true,
            highFilterQuality = true,
            autoMagicBytesOnScroll = true,
            autoSmartIndexing = true,
            cosmicOrbitFullFx = true,
            flipToLockSensor = true,
        )
    }

    fun toMotionLevel(): MotionLevel = when (this) {
        LITE -> MotionLevel.OFF
        STANDARD -> MotionLevel.CALM
        EXTRA, PREMIUM, CUSTOM -> MotionLevel.PREMIUM
    }

    fun applyToOrbit(current: CosmicOrbitConfig): CosmicOrbitConfig = when (this) {
        LITE -> current.copy(
            particleEnabled = false,
            particleCount = 0,
            ringsEnabled = false,
            ringCount = 1,
            backgroundBlur = 0f,
            bloomIntensity = 0f,
            glowIntensity = 0.35f,
            openingDuration = 200,
            closingDuration = 150,
            nodeStaggerDelay = 0,
            targetFps = 30,
            reduceMotion = true,
        )
        STANDARD -> current.copy(
            particleEnabled = true,
            particleCount = 24,
            ringsEnabled = true,
            ringCount = 2,
            backgroundBlur = 0f,
            bloomIntensity = 0.2f,
            glowIntensity = 0.65f,
            openingDuration = 550,
            closingDuration = 280,
            nodeStaggerDelay = 25,
            targetFps = 45,
            reduceMotion = false,
        )
        EXTRA -> current.copy(
            particleEnabled = true,
            particleCount = 48,
            ringsEnabled = true,
            ringCount = 4,
            backgroundBlur = 0f,
            bloomIntensity = 0.6f,
            glowIntensity = 0.9f,
            openingDuration = 850,
            closingDuration = 360,
            nodeStaggerDelay = 45,
            targetFps = 60,
            reduceMotion = false,
        )
        PREMIUM -> current.copy(
            particleEnabled = true,
            particleCount = 65,
            ringsEnabled = true,
            ringCount = 5,
            backgroundBlur = 18f,
            bloomIntensity = 1f,
            glowIntensity = 1f,
            openingDuration = 1200,
            closingDuration = 450,
            nodeStaggerDelay = 80,
            targetFps = 60,
            reduceMotion = false,
        )
        CUSTOM -> current
    }

    companion object {
        val selectablePresets = listOf(LITE, STANDARD, EXTRA, PREMIUM)

        fun fromId(id: String?): PerformancePreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: STANDARD
    }
}

/** Snapshot immutable konfigurasi efek & optimasi performa yang dibaca cepat oleh Compose & Repository. */
@Immutable
data class PerformanceConfig(
    // Visual
    val animatedMeshBg: Boolean = true,
    val glassEffects: Boolean = true,
    val backgroundBlur: Boolean = true,
    // Animasi
    val screenTransitions: Boolean = true,
    val staggerAnimations: Boolean = true,
    val springInteractions: Boolean = true,
    val themeColorAnimation: Boolean = true,
    val thumbFadeAnimation: Boolean = true,
    // Media
    val highResGridThumbs: Boolean = true,
    val highFilterQuality: Boolean = true,
    val autoMagicBytesOnScroll: Boolean = true,
    // Proses Latar
    val autoSmartIndexing: Boolean = true,
    val cosmicOrbitFullFx: Boolean = true,
    val flipToLockSensor: Boolean = true,
) {
    /** Kembalikan preset jika seluruh sakelar persis cocok, atau CUSTOM jika sudah diubah manual. */
    fun matchingPreset(): PerformancePreset =
        PerformancePreset.selectablePresets.firstOrNull { it.toConfig() == this }
            ?: PerformancePreset.CUSTOM

    /** Durasi transisi layar adaptif (150ms–200ms cepat untuk Lite, lebih halus untuk Standar/Modern). */
    fun transitionDurationMs(): Int = when {
        !screenTransitions -> 170
        staggerAnimations -> 380
        else -> 240
    }

    /** Radius kartu adaptif: 14dp–16dp tajam & ringan pada mode tanpa kaca (Lite). */
    fun surfaceRadiusDp(packRadiusDp: Float): Float =
        if (!glassEffects) packRadiusDp.coerceIn(14f, 16f) else packRadiusDp

    /** Batas item per halaman di grid galeri agar RAM tidak menumpuk saat koleksi sangat besar. */
    fun galleryPageSize(): Int = when {
        !highResGridThumbs && !glassEffects -> 120
        !highResGridThumbs -> 240
        else -> 600
    }

    fun gridThumbMaxPx(columns: Int): Int {
        val base = 1080 / columns.coerceIn(2, 5)
        return when {
            highResGridThumbs -> base.coerceIn(180, 540)
            !glassEffects -> base.coerceIn(120, 220)
            else -> base.coerceIn(144, 300)
        }
    }

    /** Faktor skala ukuran LruCache thumbnail agar aman dari GC/OOM di HP RAM rendah. */
    fun cacheBudgetDivisor(): Int = when {
        !highResGridThumbs && !glassEffects -> 18
        !highResGridThumbs -> 12
        else -> 8
    }

    /** Apakah ada efek visual berat yang sedang aktif (untuk catatan halus non-blokir pada Tier Lite). */
    fun hasHeavyEffects(): Boolean =
        animatedMeshBg || backgroundBlur || staggerAnimations || cosmicOrbitFullFx || highResGridThumbs
}

/** Klasifikasi 3 tingkat perangkat untuk rekomendasi awal otomatis tanpa mengunci fitur apa pun. */
enum class DeviceTier(val id: String, val label: String) {
    LITE("lite", "Lite"),
    STANDARD("standard", "Standar"),
    MODERN("modern", "Modern"),
    ;

    fun recommendedPreset(): PerformancePreset = when (this) {
        LITE -> PerformancePreset.LITE
        STANDARD -> PerformancePreset.STANDARD
        MODERN -> PerformancePreset.PREMIUM
    }
}

/** Hasil analisis spesifikasi perangkat untuk rekomendasi Mode Performa otomatis. */
@Immutable
data class DeviceTierInfo(
    val totalRamMb: Long,
    val memoryClassMb: Int,
    val isLowRamDevice: Boolean,
    val sdkInt: Int,
    val cpuCores: Int,
    val tier: DeviceTier,
    val recommended: PerformancePreset,
    val reason: String,
) {
    val totalRamGbLabel: String
        get() {
            val gb = totalRamMb / 1024.0
            return if (gb >= 1.0) String.format(java.util.Locale.US, "%.1f GB", gb) else "$totalRamMb MB"
        }
}

/** Detektor perangkat utama berbasis total RAM, jumlah core CPU, flag low-RAM, dan Android API. */
object DeviceTierDetector {
    @Volatile
    private var cached: DeviceTierInfo? = null

    fun detect(ctx: Context): DeviceTierInfo {
        cached?.let { return it }
        val appCtx = ctx.applicationContext
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(memInfo) }

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
        val memClassMb = runCatching { am?.memoryClass ?: 192 }.getOrDefault(192)
        val isLowRam = runCatching { am?.isLowRamDevice ?: false }.getOrDefault(false)
        val sdk = Build.VERSION.SDK_INT
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)

        // HP 3 GB umumnya melaporkan ~2.8–3.07 GiB, HP 6 GB melaporkan ~5.6–6.0 GiB di ActivityManager.
        val (tier, reason) = when {
            isLowRam || totalRamMb <= 3200L || sdk < 31 ->
                DeviceTier.LITE to "RAM ≤ 3 GB atau Android < 12 — preset Lite direkomendasikan agar ringan & anti-Force Close."
            totalRamMb >= 5600L && sdk >= 31 ->
                DeviceTier.MODERN to "RAM ≥ 6 GB & Android 12+ — preset Premium siap menjalankan blur, spring & partikel penuh."
            else ->
                DeviceTier.STANDARD to "Spesifikasi menengah — preset Standar memberi keseimbangan terbaik antara tampilan & kecepatan."
        }

        return DeviceTierInfo(
            totalRamMb = totalRamMb,
            memoryClassMb = memClassMb,
            isLowRamDevice = isLowRam,
            sdkInt = sdk,
            cpuCores = cores,
            tier = tier,
            recommended = tier.recommendedPreset(),
            reason = reason,
        ).also { cached = it }
    }
}

/** Alias kompatibilitas untuk pemanggil lama. */
object DevicePerformanceDetector {
    fun detect(ctx: Context): DeviceTierInfo = DeviceTierDetector.detect(ctx)
}

/** Cache cepat in-memory tanpa overhead SharedPreferences untuk hot-path UI & Repository. */
object PerformanceRuntime {
    @Volatile var preset: PerformancePreset = PerformancePreset.STANDARD
        private set
    @Volatile var config: PerformanceConfig = PerformancePreset.STANDARD.toConfig()
        private set

    fun sync(preset: PerformancePreset, config: PerformanceConfig) {
        this.preset = preset
        this.config = config
        runCatching { ThumbCache.syncBudget() }
        runCatching { CloudGalleryStore.syncThumbBudget() }
    }
}
