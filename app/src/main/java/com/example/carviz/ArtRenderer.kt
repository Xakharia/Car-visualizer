package com.example.carviz

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import java.io.ByteArrayOutputStream
import kotlin.math.max

class ArtRenderer(private val size: Int = 320) {
    private val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bitmap)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var displayLevels = FloatArray(BANDS)
    private var ghostLevels = FloatArray(BANDS)

    fun reset() {
        displayLevels = FloatArray(BANDS)
        ghostLevels = FloatArray(BANDS)
    }

    fun render(bars: FloatArray): ByteArray {
        val count = bars.size.coerceAtLeast(1)
        if (displayLevels.size != count) {
            displayLevels = FloatArray(count)
            ghostLevels = FloatArray(count)
        }

        canvas.drawColor(Color.rgb(10, 10, 24))

        val horizontalMargin = size * 0.14f
        val usableWidth = size - horizontalMargin * 2f
        val slot = usableWidth / count
        val gap = slot * 0.22f
        val mid = size * 0.45f   // a bit above centre, because car controls cover the bottom

        for (i in 0 until count) {
            val target = bars[i].coerceIn(0f, 1f)
            // Fast attack, smooth exponential fade-out decay (tuned for 50ms frames)
            displayLevels[i] = if (target >= displayLevels[i]) {
                target
            } else {
                max(target, displayLevels[i] * 0.90f)
            }
            // Slower fading afterglow envelope (tuned for 50ms frames)
            ghostLevels[i] = if (displayLevels[i] >= ghostLevels[i]) {
                displayLevels[i]
            } else {
                max(displayLevels[i], ghostLevels[i] * 0.96f)
            }

            val hue = 180f + (150f * i / count.coerceAtLeast(2).let { if (count == 1) 1 else count - 1 })
            val baseColor = Color.HSVToColor(floatArrayOf(hue, 0.88f, 1f))
            val brightColor = Color.HSVToColor(floatArrayOf(hue, 0.55f, 1f))
            val fadedTipColor = Color.argb(
                28,
                Color.red(baseColor),
                Color.green(baseColor),
                Color.blue(baseColor),
            )

            val left = horizontalMargin + i * slot + gap * 0.5f
            val right = horizontalMargin + (i + 1) * slot - gap * 0.5f
            val cornerRadius = (right - left) * 0.35f

            // 1. Fading outer afterglow trail (ghost envelope)
            val ghostLevel = ghostLevels[i]
            if (ghostLevel > 0.01f) {
                val ghostHalf = 10f + ghostLevel * size * 0.40f
                val ghostTop = mid - ghostHalf
                val ghostBottom = mid + ghostHalf
                val ghostAlpha = ((ghostLevel * 0.55f + 0.15f) * 140).toInt().coerceIn(0, 160)
                val ghostEdge = Color.argb(0, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                val ghostCenter = Color.argb(ghostAlpha, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))

                fadePaint.shader = LinearGradient(
                    0f, ghostTop, 0f, ghostBottom,
                    intArrayOf(ghostEdge, ghostCenter, ghostEdge),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRoundRect(
                    left - 4f,
                    ghostTop,
                    right + 4f,
                    ghostBottom,
                    cornerRadius + 4f,
                    cornerRadius + 4f,
                    fadePaint,
                )
            }

            // 2. Main 3-band bar with vertical gradient fading softly toward top & bottom tips
            val level = displayLevels[i]
            val half = 8f + level * size * 0.36f
            val top = mid - half
            val bottom = mid + half

            corePaint.shader = LinearGradient(
                0f, top, 0f, bottom,
                intArrayOf(fadedTipColor, baseColor, brightColor, baseColor, fadedTipColor),
                floatArrayOf(0f, 0.22f, 0.5f, 0.78f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRoundRect(left, top, right, bottom, cornerRadius, cornerRadius, corePaint)
        }

        return ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it)
            it.toByteArray()
        }
    }
}
