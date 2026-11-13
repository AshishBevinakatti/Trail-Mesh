package com.example.mini_project.map.overlay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat

object MapMarkerHelper {

    fun createHikerMarkerDrawable(
        context: Context,
        isSelf: Boolean = false,
        isDirect: Boolean = true,
        isSos: Boolean = false,
        label: String = "",
        bearing: Float? = null
    ): Drawable {
        val sizePx = 64
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val center = sizePx / 2f

        val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                isSos -> 0x44D32F2F.toInt() // Red pulse
                isSelf -> 0x441976D2.toInt() // Blue pulse
                isDirect -> 0x44388E3C.toInt() // Green pulse
                else -> 0x44FFA000.toInt() // Amber pulse
            }
        }

        // Outer soft pulse halo
        canvas.drawCircle(center, center, center - 2f, outerPaint)

        // When self user has bearing (direction of travel), draw a sharp navigation arrow / chevron pointing UP (0 deg)
        if (isSelf && bearing != null) {
            val arrowPath = android.graphics.Path().apply {
                moveTo(center, center - 20f) // Arrowhead tip pointing UP
                lineTo(center + 14f, center + 14f) // Bottom-right wing
                lineTo(center, center + 6f) // Inner notch
                lineTo(center - 14f, center + 14f) // Bottom-left wing
                close()
            }

            val arrowFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = 0xFF1976D2.toInt() // Vibrant blue
            }

            val arrowStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
                color = 0xFFFFFFFF.toInt() // Crisp white outline
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }

            canvas.drawPath(arrowPath, arrowFillPaint)
            canvas.drawPath(arrowPath, arrowStrokePaint)

            // Small center core dot
            val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = 0xFFFFFFFF.toInt()
            }
            canvas.drawCircle(center, center + 2f, 2.5f, centerDotPaint)

            return BitmapDrawable(context.resources, bitmap)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = 0xFFFFFFFF.toInt()
        }

        val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                isSos -> 0xFFD32F2F.toInt()
                isSelf -> 0xFF1976D2.toInt()
                isDirect -> 0xFF2E7D32.toInt()
                else -> 0xFFFF8F00.toInt()
            }
        }

        // Solid core
        canvas.drawCircle(center, center, center * 0.55f, innerPaint)
        // White border
        canvas.drawCircle(center, center, center * 0.55f, strokePaint)

        return BitmapDrawable(context.resources, bitmap)
    }

    fun createCheckpointMarkerDrawable(
        context: Context,
        sequence: Int,
        passedCount: Int,
        totalHikers: Int,
        hasLocalPassed: Boolean
    ): Drawable {
        val widthPx = 90
        val heightPx = 54
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (hasLocalPassed) 0xFF2E7D32.toInt() else 0xFFE65100.toInt() // Green if passed, deep Amber/Orange if pending
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0xFFFFFFFF.toInt()
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 20f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFE0E0E0.toInt()
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        // Draw pill/badge background
        val rect = android.graphics.RectF(2f, 2f, widthPx - 2f, heightPx - 2f)
        canvas.drawRoundRect(rect, 14f, 14f, bgPaint)
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

        // Draw CP text & count
        canvas.drawText("CP $sequence", widthPx / 2f, 22f, textPaint)
        val countText = if (totalHikers > 0) "$passedCount/$totalHikers" else "$passedCount passed"
        canvas.drawText(countText, widthPx / 2f, 42f, subTextPaint)

        return BitmapDrawable(context.resources, bitmap)
    }
}
