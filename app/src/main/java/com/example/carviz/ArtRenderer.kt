package com.example.carviz

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream

class ArtRenderer(private val size: Int = 320) {
    private val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun render(bars: FloatArray): ByteArray {
        canvas.drawColor(Color.rgb(10, 10, 24))
        val slot = size.toFloat() / bars.size
        val mid = size * 0.45f   // a bit above centre, because car controls cover the bottom
        bars.forEachIndexed { i, level ->
            paint.color = Color.HSVToColor(floatArrayOf(180f + 150f * i / bars.size, 0.85f, 1f))
            val half = 4f + level * size * 0.38f
            canvas.drawRoundRect(i * slot + 3, mid - half, (i + 1) * slot - 3, mid + half, 6f, 6f, paint)
        }
        return ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it)
            it.toByteArray()
        }
    }
}
