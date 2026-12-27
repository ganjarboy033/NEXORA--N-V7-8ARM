package com.nexoracloud.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.nexoracloud.app.data.AppMode
import com.nexoracloud.app.data.SettingsStore
import com.nexoracloud.app.ui.components.GlassField
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.authenticate

@Composable
internal fun CategorySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String = "",
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val t = Nx.tokens
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, color = if (enabled) t.palette.text else t.palette.muted, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(subtitle, color = t.palette.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            modifier = if (tag.isNotBlank()) Modifier.testTag(tag) else Modifier,
        )
    }
}

@Composable
internal fun AppModePickerCard(
    settings: SettingsStore,
    onRequestSantaiSetup: () -> Unit,
) {
    val t = Nx.tokens
    val ctx = LocalContext.current
    val active = settings.appMode
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Mode Aplikasi", color = t.palette.text, fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp)
                Text(
                    "Terpisah dari Mode Performa & mode tampilan galeri.",
                    color = t.palette.muted,
                    fontSize = 11.5.sp,
                )
            }
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(t.accent.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(active.label, color = t.accent, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
            }
        }

        AppMode.selectableModes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { mode ->
                    val selected = active == mode
                    val shape = RoundedCornerShape(18.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 78.dp)
                            .clip(shape)
                            .background(if (selected) t.accent.copy(alpha = 0.15f) else t.palette.surface.copy(alpha = if (t.perf.glassEffects) 0.65f else 0.94f))
                            .border(if (selected) 2.dp else 1.dp, if (selected) t.accent else t.palette.muted.copy(alpha = 0.22f), shape)
                            .clickable {
                                if (mode == AppMode.SANTAI) {
                                    onRequestSantaiSetup()
                                } else if (active == AppMode.PRIVASI && settings.bool("app_lock")) {
                                    val act = ctx as? FragmentActivity
                                    if (act != null) {
                                        authenticate(act, "Keluar dari Mode Privasi") { ok, err ->
                                            if (ok) {
                                                settings.applyAppMode(mode)
                                                Toast.makeText(ctx, "Mode ${mode.label} aktif", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(ctx, err ?: "Verifikasi dibatalkan", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } else {
                                        settings.applyAppMode(mode)
                                    }
                                } else {
                                    settings.applyAppMode(mode)
                                    Toast.makeText(ctx, "Mode ${mode.label} diterapkan", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(12.dp)
                            .testTag("app_mode_${mode.id}"),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                mode.label,
                                color = if (selected) t.accent else t.palette.text,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp,
                            )
                            Text(
                                mode.tagline,
                                color = t.palette.muted,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                maxLines = 3,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SantaiSetupDialog(
    settings: SettingsStore,
    onDismiss: () -> Unit,
    onConfirmed: (provider: String, prefix: String) -> Unit,
) {
    val t = Nx.tokens
    val options = remember {
        listOf(
            SettingsStore.PROVIDER_TELEGRAM to "Telegram",
            SettingsStore.PROVIDER_GDRIVE to "Google Drive",
            SettingsStore.PROVIDER_GITHUB to "GitHub",
            SettingsStore.PROVIDER_WEBDAV to "WebDAV",
            SettingsStore.PROVIDER_FTP to "FTP/SFTP",
            SettingsStore.PROVIDER_S3 to "S3/R2",
            SettingsStore.PROVIDER_DROPBOX to "Dropbox",
        )
    }
    var target by remember { mutableStateOf(settings.str("ab_target", SettingsStore.PROVIDER_TELEGRAM)) }
    var prefix by remember { mutableStateOf(settings.str("upload_prefix", "Cadangan")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Siapkan Mode Santai", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Pilih cloud tujuan & awalan folder sekali di awal. Semua tetap bisa diubah kapan saja di menu Otomatisasi.",
                    color = t.palette.muted,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                )
                Text("Cloud tujuan:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (id, label) ->
                        val picked = target == id
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(if (picked) t.accent else t.palette.surface)
                                .border(1.dp, if (picked) t.accent else t.palette.muted.copy(alpha = 0.28f), CircleShape)
                                .clickable { target = id }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, color = if (picked) Color.White else t.palette.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                GlassField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    label = "Awalan folder cadangan",
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirmed(target, prefix.trim().ifEmpty { "Cadangan" }) }) {
                Text("Aktifkan Santai", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
