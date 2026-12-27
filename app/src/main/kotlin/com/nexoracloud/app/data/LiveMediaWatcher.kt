package com.nexoracloud.app.data

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce

/**
 * Pengamat perubahan MediaStore secara real-time saat aplikasi aktif.
 * Menggunakan ContentObserver pada Images, Video, dan Files dengan debounce agar
 * tangkapan kamera/unduhan beruntun tergabung menjadi satu pembaruan galeri & notifikasi.
 */
@OptIn(FlowPreview::class)
@Composable
fun LiveMediaObserverEffect(
    ctx: Context,
    vm: NexoraViewModel,
    hasAccess: Boolean,
    enabled: Boolean,
) {
    val triggerFlow = remember {
        MutableSharedFlow<Unit>(
            extraBufferCapacity = 16,
            onBufferOverflow = BufferOverflow.DROP_OLDEST,
        )
    }

    LaunchedEffect(hasAccess, enabled) {
        if (!hasAccess || !enabled) return@LaunchedEffect
        triggerFlow
            .debounce(850L)
            .collect {
                vm.detectNewMediaSilently(notifyIfDetected = true)
            }
    }

    DisposableEffect(ctx, hasAccess, enabled) {
        if (!hasAccess || !enabled) return@DisposableEffect onDispose {}

        val resolver = ctx.applicationContext.contentResolver
        val mainHandler = Handler(Looper.getMainLooper())
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                triggerFlow.tryEmit(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                triggerFlow.tryEmit(Unit)
            }
        }

        val uris = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external"),
        )
        uris.forEach { uri ->
            runCatching { resolver.registerContentObserver(uri, true, observer) }
        }

        onDispose {
            runCatching { resolver.unregisterContentObserver(observer) }
        }
    }
}
