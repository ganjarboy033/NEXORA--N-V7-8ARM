package com.nexoracloud.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexoracloud.app.data.FileHighlightConfig
import com.nexoracloud.app.data.FileHighlightMode
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.data.blinkHighlight
import com.nexoracloud.app.ui.components.GlassSurface
import com.nexoracloud.app.ui.theme.Nx

private val CustomSwatches = listOf(
    0xFF38BDF8L,
    0xFFF43F5EL,
    0xFF22C55EL,
    0xFFF97316L,
    0xFFE879F9L,
    0xFF6366F1L,
    0xFF14B8A6L,
    0xFFFFFFFFL,
)

@Composable
fun HighlightSettingsScreen(
    settings: SettingsStore,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val t = Nx.tokens
    val cfg = settings.fileHighlightConfig
    var previewReplay by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()

    val initialHue = remember(cfg.customColorArgb) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(cfg.customColorArgb.toInt(), hsv)
        hsv[0]
    }
    var hue by remember(cfg.customColorArgb) { mutableFloatStateOf(initialHue) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) {
            PinnedScreenHeader("Highlight File & Auto-Locate", onBack, scrolled = scrollState.value > 6)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .verticalScroll(scrollState)
                .navigationBarsPadding()
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .padding(horizontal = 14.dp)
                .padding(top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Kartu pratinjau langsung
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hl_preview_card"),
                shape = RoundedCornerShape(22.dp),
                strong = true,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Pratinjau Efek Kedip (5 Detik)",
                                color = t.palette.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                            Text(
                                "Aktif saat mengetuk 'Lihat File' dari notifikasi atau Riwayat Transfer.",
                                color = t.palette.muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .clickable { previewReplay++ }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Uji Kedip", color = t.accent, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }

                    val sampleShape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .blinkHighlight(
                                active = cfg.enabled,
                                config = cfg,
                                shape = sampleShape,
                                durationMs = 5_000L,
                                key = "$previewReplay:${cfg.mode}:${cfg.customColorArgb}:${cfg.enabled}",
                            )
                            .clip(sampleShape)
                            .background(t.palette.variant.copy(alpha = 0.72f))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(t.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.InsertDriveFile, "Contoh file", tint = t.accent, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Laporan_Nexora_2026.zip",
                                color = t.palette.text,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                            )
                            Text(
                                "14.2 MB • ZIP • Cadangan/Dokumen",
                                color = t.palette.muted,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                }
            }

            // Sakelar utama
            GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, "Aktifkan highlight", tint = t.accent, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Efek Highlight Kedip-Kedip",
                            color = t.palette.text,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        )
                        Text(
                            "Otomatis menyala 5 detik lalu berhenti lembut setelah auto-scroll.",
                            color = t.palette.muted,
                            fontSize = 11.5.sp,
                        )
                    }
                    Switch(
                        checked = cfg.enabled,
                        onCheckedChange = {
                            settings.updateFileHighlightConfig(cfg.copy(enabled = it))
                            previewReplay++
                        },
                        modifier = Modifier.testTag("hl_enable_switch"),
                    )
                }
            }

            // Pilihan mode warna
            Text(
                "MODE WARNA HIGHLIGHT",
                color = t.accent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(start = 8.dp, top = 6.dp),
            )

            GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    FileHighlightMode.entries.forEach { mode ->
                        val selected = cfg.mode == mode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clickable {
                                    settings.updateFileHighlightConfig(cfg.copy(mode = mode))
                                    previewReplay++
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("hl_mode_${mode.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            if (mode == FileHighlightMode.RGB) {
                                Box(
                                    Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.sweepGradient(
                                                listOf(
                                                    Color(0xFFFF3CAC),
                                                    Color(0xFFFACC15),
                                                    Color(0xFF06E5C8),
                                                    Color(0xFF2B86C5),
                                                    Color(0xFFA855F7),
                                                    Color(0xFFFF3CAC),
                                                ),
                                            ),
                                        ),
                                )
                            } else {
                                val swatchColor = if (mode == FileHighlightMode.CUSTOM) cfg.customColor else mode.previewColor
                                Box(
                                    Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                )
                            }
                            Column(Modifier.weight(1f)) {
                                Text(
                                    mode.label,
                                    color = t.palette.text,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                )
                                Text(
                                    mode.subtitle,
                                    color = t.palette.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, "Dipilih", tint = t.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (cfg.mode == FileHighlightMode.CUSTOM) {
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Palette, "Warna kustom", tint = t.accent, modifier = Modifier.size(18.dp))
                            Text("Pilih Warna Kustom", color = t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            CustomSwatches.forEach { argb ->
                                val c = Color(argb.toInt())
                                val sel = cfg.customColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (sel) 2.5.dp else 1.dp,
                                            color = if (sel) Color.White else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape,
                                        )
                                        .clickable {
                                            settings.updateFileHighlightConfig(cfg.copy(customColorArgb = argb))
                                            previewReplay++
                                        },
                                )
                            }
                        }
                        Column {
                            Text("Geser Spektrum Hue", color = t.palette.muted, fontSize = 11.5.sp)
                            Slider(
                                value = hue,
                                onValueChange = { nextHue ->
                                    hue = nextHue
                                    val rgb = android.graphics.Color.HSVToColor(floatArrayOf(nextHue, 0.85f, 1f))
                                    val colorLong = Color(rgb).toArgb().toLong() and 0xFFFFFFFFL
                                    settings.updateFileHighlightConfig(cfg.copy(customColorArgb = colorLong))
                                },
                                valueRange = 0f..360f,
                                colors = SliderDefaults.colors(
                                    thumbColor = cfg.customColor,
                                    activeTrackColor = cfg.customColor,
                                ),
                            )
                        }
                    }
                }
            }

            ResetActionButton(
                label = "Reset Highlight File",
                tag = "hl_reset_btn",
                message = "Kembalikan setelan Highlight File ke bawaan (aktif, Neon Ungu)?",
                onConfirmReset = {
                    settings.updateFileHighlightConfig(FileHighlightConfig())
                    previewReplay++
                },
            )
        }
    }
}
