package com.nexoracloud.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nexoracloud.app.data.DualPaneBookmark
import com.nexoracloud.app.data.DualPaneEntry
import com.nexoracloud.app.data.GallerySource
import com.nexoracloud.app.ui.theme.Nx
import com.nexoracloud.app.util.humanSize
import java.io.File
import java.text.DateFormat
import java.util.Date

enum class DualPaneMassAction {
    COPY,
    MOVE,
    LINK,
    RENAME,
    DELETE,
    COMPRESS,
    PROPERTIES,
    ADD_BOOKMARK,
    OPEN_WITH,
    SHARE,
}

@Composable
fun DualPaneMassActionDialog(
    selected: List<DualPaneEntry>,
    targetLabel: String,
    onDismiss: () -> Unit,
    onAction: (DualPaneMassAction) -> Unit,
) {
    val t = Nx.tokens
    val hasFolder = selected.any { it.isDirectory }
    val allLocalReadable = selected.all { it.source == GallerySource.LOCAL && it.localFile?.isFile == true }
    val canRename = selected.size == 1
    val canOpenWith = selected.size == 1 && !hasFolder
    val canShare = selected.isNotEmpty() && !hasFolder && (selected.size == 1 || allLocalReadable)

    val openWithDisabledHint = when {
        hasFolder -> "Nonaktif: folder tidak dapat dibuka langsung"
        selected.size != 1 -> "Nonaktif: pilih tepat 1 berkas"
        else -> null
    }
    val shareDisabledHint = when {
        hasFolder -> "Nonaktif: folder tidak bisa dibagikan langsung (kompres .zip dulu)"
        selected.size > 1 && !allLocalReadable -> "Nonaktif: pilih 1 item cloud atau beberapa file lokal"
        else -> null
    }

    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dp_mass_action_dialog"),
            shape = RoundedCornerShape(24.dp),
            strong = true,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Aksi Massal (${selected.size} item)",
                            color = t.palette.text,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp,
                        )
                        Text(
                            if (selected.size == 1) selected.first().name
                            else "${selected.count { !it.isDirectory }} berkas • ${selected.count { it.isDirectory }} folder",
                            color = t.palette.muted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "Tutup menu", tint = t.palette.muted)
                    }
                }
                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.14f))

                MassMenuItem(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Salin ke $targetLabel",
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_copy",
                ) { onDismiss(); onAction(DualPaneMassAction.COPY) }

                MassMenuItem(
                    icon = Icons.AutoMirrored.Rounded.DriveFileMove,
                    label = "Pindah ke $targetLabel",
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_move",
                ) { onDismiss(); onAction(DualPaneMassAction.MOVE) }

                MassMenuItem(
                    icon = Icons.Rounded.Link,
                    label = "Tautan",
                    subtitle = "Salin URL / path item terpilih",
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_link",
                ) { onDismiss(); onAction(DualPaneMassAction.LINK) }

                MassMenuItem(
                    icon = Icons.Rounded.DriveFileRenameOutline,
                    label = "Ganti nama",
                    subtitle = if (!canRename) "Pilih tepat 1 item untuk ganti nama" else null,
                    enabled = canRename,
                    tag = "dp_mass_rename",
                ) { onDismiss(); onAction(DualPaneMassAction.RENAME) }

                MassMenuItem(
                    icon = Icons.Rounded.Delete,
                    label = "Hapus",
                    tint = Color(0xFFEF4444),
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_delete",
                ) { onDismiss(); onAction(DualPaneMassAction.DELETE) }

                MassMenuItem(
                    icon = Icons.Rounded.FolderZip,
                    label = "Kompres",
                    subtitle = "Buat arsip .zip di panel aktif",
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_compress",
                ) { onDismiss(); onAction(DualPaneMassAction.COMPRESS) }

                MassMenuItem(
                    icon = Icons.Rounded.Info,
                    label = "Properti",
                    subtitle = "Ukuran, jumlah item & metadata",
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_properties",
                ) { onDismiss(); onAction(DualPaneMassAction.PROPERTIES) }

                MassMenuItem(
                    icon = Icons.Rounded.BookmarkAdd,
                    label = "Tambahkan ke bookmark",
                    enabled = selected.isNotEmpty(),
                    tag = "dp_mass_bookmark",
                ) { onDismiss(); onAction(DualPaneMassAction.ADD_BOOKMARK) }

                HorizontalDivider(color = t.palette.muted.copy(alpha = 0.14f))

                MassMenuItem(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "Buka dengan...",
                    subtitle = openWithDisabledHint ?: "Buka berkas menggunakan aplikasi lain",
                    enabled = canOpenWith,
                    tag = "dp_mass_open_with",
                ) { onDismiss(); onAction(DualPaneMassAction.OPEN_WITH) }

                MassMenuItem(
                    icon = Icons.Rounded.Share,
                    label = "Bagikan",
                    subtitle = shareDisabledHint ?: "Kirim berkas ke aplikasi eksternal",
                    enabled = canShare,
                    tag = "dp_mass_share",
                ) { onDismiss(); onAction(DualPaneMassAction.SHARE) }
            }
        }
    }
}

@Composable
private fun MassMenuItem(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    tint: Color? = null,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    val t = Nx.tokens
    val effectiveTint = tint ?: t.accent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.38f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) effectiveTint else t.palette.muted, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = if (enabled) (tint ?: t.palette.text) else t.palette.muted,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, color = t.palette.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun DualPanePropertiesDialog(
    entries: List<DualPaneEntry>,
    onDismiss: () -> Unit,
) {
    val t = Nx.tokens
    val filesCount = entries.count { !it.isDirectory }
    val dirsCount = entries.count { it.isDirectory }
    val totalSize = entries.sumOf { e ->
        if (!e.isDirectory) e.sizeBytes
        else e.localFile?.let { computeDirSizeCapped(it) } ?: 0L
    }
    val fmt = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    val latestMod = entries.maxOfOrNull { it.dateMs } ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (entries.size == 1) entries.first().name else "Properti (${entries.size} item)",
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PropRow("Sumber", entries.firstOrNull()?.source?.displayName ?: "-")
                PropRow("Jenis", "$filesCount berkas, $dirsCount folder")
                PropRow("Total Ukuran", humanSize(totalSize))
                if (entries.size == 1) {
                    val e = entries.first()
                    PropRow("Path", e.fullPath.ifBlank { "/" })
                    if (!e.isDirectory) PropRow("MIME / Ekstensi", e.mime.ifBlank { e.extension.uppercase() })
                } else {
                    PropRow("Folder Induk", entries.firstOrNull()?.parentFolder?.ifBlank { "/" } ?: "/")
                }
                if (latestMod > 0L) PropRow("Modifikasi Terakhir", fmt.format(Date(latestMod)))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", color = t.accent, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun PropRow(label: String, value: String) {
    val t = Nx.tokens
    Column {
        Text(label, color = t.palette.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = t.palette.text, fontSize = 12.5.sp)
    }
}

private fun computeDirSizeCapped(dir: File): Long {
    var total = 0L
    var visited = 0
    val stack = ArrayDeque<File>()
    stack.add(dir)
    while (stack.isNotEmpty() && visited < 4000) {
        val cur = stack.removeLast()
        val list = runCatching { cur.listFiles() }.getOrNull() ?: continue
        for (f in list) {
            visited++
            if (f.isFile) total += f.length() else if (f.isDirectory) stack.add(f)
        }
    }
    return total
}

@Composable
fun DualPaneBookmarksDialog(
    bookmarks: List<DualPaneBookmark>,
    onDismiss: () -> Unit,
    onSelect: (DualPaneBookmark) -> Unit,
    onRemove: (DualPaneBookmark) -> Unit,
) {
    val t = Nx.tokens
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Bookmarks, contentDescription = null, tint = t.accent)
                Text("Bookmark Folder", fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            if (bookmarks.isEmpty()) {
                Text("Belum ada bookmark. Pilih folder/file lalu pilih \"Tambahkan ke bookmark\".", color = t.palette.muted, fontSize = 12.5.sp)
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    bookmarks.forEach { b ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(t.palette.variant.copy(alpha = 0.45f))
                                .clickable { onSelect(b); onDismiss() }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(b.label, color = t.palette.text, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${b.source.displayName} • ${b.folderPath.ifBlank { "/" }}", color = t.palette.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onRemove(b) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Hapus bookmark", tint = t.palette.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
    )
}
