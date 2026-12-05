package com.gps.gpscamerastamps.stamp

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.provider.CalendarContract
import androidx.core.R
import androidx.core.graphics.toRect
import com.gps.gpscamerastamps.data.StampConfig
import com.gps.gpscamerastamps.data.StampData
import com.gps.gpscamerastamps.data.StampTemplate
import com.gps.gpscamerastamps.map.MapRenderer
import com.gps.gpscamerastamps.map.StreetMapView
import com.gps.gpscamerastamps.util.Formatters
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Draws a GPS stamp onto any canvas. One implementation serves three call
 * sites so the burned-in result always matches the live preview:
 *
 *  1. the camera overlay ([StampOverlayView]),
 *  2. the photo editor preview,
 *  3. the final full-resolution bitmap before saving.
 *
 * All geometry is expressed as a fraction of the target width, so the layout
 * scales cleanly from a small preview to a 4000px photo.
 */
object StampRenderer {

    private const val WHITE = 0xF2FFFFFF // 95% white card
    private const val INK = 0xFF1C2921.toInt()
    private const val INK2 = 0xFF65746A.toInt()
    private const val PRIMARY = 0xFF236B4A.toInt()

    private val miniMaps = ConcurrentHashMap<String, Bitmap>()

    fun draw(
        canvas: Canvas,
        width: Float,
        config: StampConfig,
        data: StampData,
        context: Context
    ) {
        if (!config.showLocation && !config.showDateTime && !config.showMap && !config.showCoordinates) return
        val lines = buildLines(config, data)
        if (lines.isEmpty()) return
        when (config.template) {
            StampTemplate.CLASSIC -> drawClassic(canvas, width, config, data, lines, context)
            StampTemplate.SIDEBAR -> drawSidebar(canvas, canvas.height.toFloat(), config, data, lines, context)
            StampTemplate.MINIMAL -> drawMinimal(canvas, width, canvas.height.toFloat(), config, data, lines, context)
        }
    }

    private data class Lines(
        val location: String?,
        val coordinates: String?,
        val dateTime: String
    ) {
        fun isEmpty(): Boolean = location == null && coordinates == null && dateTime.isEmpty()
    }

    private fun buildLines(config: StampConfig, data: StampData): Lines {
        val loc = if (config.showLocation) {
            data.address?.takeIf { it.isNotBlank() }
                ?: data.latitude?.let {
                    "${Formatters.formatLat(it)}, ${Formatters.formatLon(data.longitude ?: it)}"
                }
        } else null
        val coords = if (config.showCoordinates && data.latitude != null && data.longitude != null) {
            "${Formatters.formatLat(data.latitude)} · ${Formatters.formatLon(data.longitude)}"
        } else null
        val time = if (config.showDateTime) Formatters.formatDateTime(data.time) else ""
        return Lines(loc, coords, time)
    }

    // ---- CLASSIC: full-width bar along the bottom -----------------------------------

    private fun drawClassic(
        canvas: Canvas, width: Float, config: StampConfig,
        data: StampData, lines: Lines, context: Context
    ) {
        val margin = width * 0.035f
        val cardH = width * 0.165f
        val bottom = canvas.height - margin
        val rect = RectF(margin, bottom - cardH, width - margin, bottom)
        drawCard(canvas, rect)

        var textLeft = rect.left + cardH * 0.18f
        if (config.showMap) {
            val thumbSize = cardH * 0.74f
            val top = rect.top + (cardH - thumbSize) / 2f
            val thumb = RectF(rect.left + cardH * 0.13f, top, rect.left + cardH * 0.13f + thumbSize, top + thumbSize)
            drawMapThumb(canvas, thumb, data, context)
            textLeft = thumb.right + cardH * 0.2f
        }
        val textWidth = rect.right - textLeft - cardH * 0.2f
        drawAccentBar(canvas, rect, textLeft, cardH)
        drawTextStack(canvas, textLeft, rect, textWidth, lines, cardH * 0.30f, cardH * 0.22f)
    }

    // ---- SIDEBAR: vertical strip on the left ----------------------------------------

    private fun drawSidebar(
        canvas: Canvas, height: Float, config: StampConfig,
        data: StampData, lines: Lines, context: Context
    ) {
        val margin = height * 0.035f
        val cardW = height * 0.30f
        val rect = RectF(margin, margin, margin + cardW, height - margin)
        drawCard(canvas, rect)

        var textTop = rect.top + cardW * 0.16f
        if (config.showMap) {
            val thumbSize = cardW * 0.72f
            val thumb = RectF(
                rect.left + (cardW - thumbSize) / 2f, rect.top + cardW * 0.14f,
                rect.left + (cardW + thumbSize) / 2f, rect.top + cardW * 0.14f + thumbSize
            )
            drawMapThumb(canvas, thumb, data, context)
            textTop = thumb.bottom + cardW * 0.2f
        }
        val textWidth = cardW * 0.76f
        val textLeft = rect.left + cardW * 0.12f
        drawTextStack(
            canvas, textLeft,
            RectF(textLeft, textTop, textLeft + textWidth, rect.bottom),
            textWidth, lines, cardW * 0.155f, cardW * 0.115f
        )
    }

    // ---- MINIMAL: compact pill bottom-right -----------------------------------------

    private fun drawMinimal(
        canvas: Canvas, width: Float, height: Float, config: StampConfig,
        data: StampData, lines: Lines, context: Context
    ) {
        val margin = width * 0.035f
        val pillH = width * 0.075f
        val headline = lines.location ?: lines.coordinates ?: lines.dateTime
        val pillW = (pillH * 4.6f).coerceAtMost(width - margin * 2)
        val rect = RectF(width - margin - pillW, height - margin - pillH, width - margin, height - margin)
        drawCard(canvas, rect)

        var textLeft = rect.left + pillH * 0.24f
        if (config.showMap) {
            val thumbSize = pillH * 0.72f
            val top = rect.top + (pillH - thumbSize) / 2f
            val thumb = RectF(rect.left + pillH * 0.14f, top, rect.left + pillH * 0.14f + thumbSize, top + thumbSize)
            drawMapThumb(canvas, thumb, data, context)
            textLeft = thumb.right + pillH * 0.18f
        }
        val textWidth = rect.right - textLeft - pillH * 0.2f
        drawAccentBar(canvas, rect, textLeft, pillH)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = pillH * 0.36f
        }
        val clipped = clipToWidth(paint, headline, textWidth)
        val fm = paint.fontMetrics
        val y = rect.top + (pillH - (fm.descent - fm.ascent)) / 2f - fm.ascent
        canvas.drawText(clipped, textLeft, y, paint)

        if (lines.dateTime.isNotEmpty() && config.showDateTime) {
            paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            paint.color = INK2
            paint.textSize = pillH * 0.26f
            val timeX = rect.right - pillH * 0.2f - paint.measureText(lines.dateTime)
            if (timeX > textLeft + paint.measureText(clipped) + pillH * 0.1f) {
                canvas.drawText(lines.dateTime, timeX, y, paint)
            }
        }
    }

    // ---- shared pieces --------------------------------------------------------------

    private fun drawCard(canvas: Canvas, rect: RectF) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
//            color = ColorStateList.valueOf("#ffffff")
            setShadowLayer(rect.height() * 0.06f, 0f, rect.height() * 0.02f, 0x55000000)
        }
        canvas.drawRoundRect(rect, rect.height() * 0.22f, rect.height() * 0.22f, paint)
    }

    private fun drawAccentBar(canvas: Canvas, rect: RectF, textLeft: Float, unit: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PRIMARY }
        val barW = unit * 0.05f
        val x = textLeft - unit * 0.11f
        canvas.drawRoundRect(x, rect.top + unit * 0.16f, x + barW, rect.bottom - unit * 0.16f, barW / 2f, barW / 2f, paint)
    }

    private fun drawTextStack(
        canvas: Canvas, left: Float, bounds: RectF, maxWidth: Float,
        lines: Lines, locSize: Float, subSize: Float
    ) {
        val locPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); textSize = locSize
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK2; textSize = subSize }

        val loc = lines.location
        val coords = lines.coordinates
        val time = lines.dateTime

        val locH = if (loc != null) locPaint.fontMetrics.let { it.descent - it.ascent } else 0f
        val subLineH = subPaint.fontMetrics.let { it.descent - it.ascent } * 1.35f
        val subCount = (if (coords != null) 1 else 0) + if (time.isNotEmpty()) 1 else 0
        if (loc == null && subCount == 0) return
        val gap = locSize * 0.14f
        val totalH = locH + (if (loc != null && subCount > 0) gap else 0f) + subLineH * subCount

        var y = bounds.top + (bounds.height() - totalH) / 2f
        if (loc != null) {
            y -= locPaint.fontMetrics.ascent
            canvas.drawText(clipToWidth(locPaint, loc, maxWidth), left, y, locPaint)
            y += locPaint.fontMetrics.descent + gap
        }
        if (coords != null) {
            y -= subPaint.fontMetrics.ascent
            canvas.drawText(clipToWidth(subPaint, coords, maxWidth), left, y, subPaint)
            y += subPaint.fontMetrics.descent + subLineH * 0.3f
        }
        if (time.isNotEmpty()) {
            y -= subPaint.fontMetrics.ascent
            canvas.drawText(clipToWidth(subPaint, time, maxWidth), left, y, subPaint)
        }
    }

    private fun clipToWidth(paint: Paint, text: String, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var clipped = text
        while (clipped.isNotEmpty() && paint.measureText("$clipped…") > maxWidth) {
            clipped = clipped.dropLast(1)
        }
        return "$clipped…"
    }

    private fun drawMapThumb(canvas: Canvas, rect: RectF, data: StampData, context: Context) {
        val size = min(rect.width(), rect.height()).toInt().coerceAtLeast(24)
        val key = "$size|${data.latitude}|${data.longitude}"
        val map = miniMaps.getOrPut(key) {
            StreetMapView.renderMiniMap(
                context = context.applicationContext,
                sizePx = size,
                style = MapRenderer.Style.STREET,
                center = 0.5f to 0.5f,
                seed = 7
            )
        }
        val src = RectF(0f, 0f, map.width.toFloat(), map.height.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        val radius = rect.height() * 0.2f
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        canvas.drawBitmap(map, src.toRect(), rect!!, paint)
        canvas.restore()
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.5f; color = 0x33000000
        }
        canvas.drawRoundRect(rect, radius, radius, stroke)
    }

    /**
     * Burns a stamp into [source] at full resolution, returning a new bitmap.
     */
    fun stampBitmap(context: Context, source: Bitmap, config: StampConfig, data: StampData): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
        val canvas = Canvas(output)
        draw(canvas, output.width.toFloat(), config, data, context.applicationContext)
        return output
    }
}
