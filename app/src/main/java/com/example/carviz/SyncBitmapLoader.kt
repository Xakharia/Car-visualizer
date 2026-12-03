package com.example.carviz

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Decodes our small frames immediately, so the car doesn't flash a blank cover between updates. */
@OptIn(UnstableApi::class)
class SyncBitmapLoader(context: Context) : BitmapLoader {
    private val fallback = DataSourceBitmapLoader.Builder(context).build()

    override fun supportsMimeType(mimeType: String) = fallback.supportsMimeType(mimeType)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = fallback.loadBitmap(uri)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        if (data.size > 100_000) return fallback.decodeBitmap(data)   // large embedded covers
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
            ?: return Futures.immediateFailedFuture(IllegalArgumentException("Bad image"))
        return Futures.immediateFuture(bitmap)
    }
}
