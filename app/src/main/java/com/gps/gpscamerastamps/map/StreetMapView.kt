package com.gps.gpscamerastamps.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.gps.gpscamerastamps.R

/**
 * A lightweight map surface used by Parking, My Location, Live Tracking and
 * Area Measurement. Renders procedural cartography plus typed markers:
 *
 *  - [currentPoint]: accuracy ring + dot
 *  - [startPoint]/[endPoint]: tracking route ends with a polyline between
 *  - [polygon]: measurement points joined by an emerald boundary
 *  - [parkingPoint]: parking pin
 *
 * Taps are reported through [onMapTap] in view coordinates for the measure screen.
 */
class StreetMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var style: MapRenderer.Style = MapRenderer.Style.STREET
        set(value) { field = value; invalidate() }

    /** Stable seed so a given screen's map never reshuffles between draws. */
    var mapSeed: Int = 7
        set(value) { field = value; invalidate() }

    /** Marker positions in 0..1 normalized coordinates. */
    var currentPoint: Pair<Float, Float>? = null
        set(value) { field = value; invalidate() }

    var parkingPoint: Pair<Float, Float>? = null
        set(value) { field = value; invalidate() }

    var startPoint: Pair<Float, Float>? = null
        set(value) { field = value; invalidate() }

    var endPoint: Pair<Float, Float>? = null
        set(value) { field = value; invalidate() }

    /** Accuracy radius in meters for the current-location ring. */
    var accuracyMeters: Float = 0f
        set(value) { field = value; invalidate() }

    /** Normalized points for a route polyline or measurement polygon. */
    var routePoints: List<Pair<Float, Float>> = emptyList()
        set(value) { field = value; invalidate() }

    /** When true [routePoints] close into a filled measurement polygon. */
    var polygonMode: Boolean = false
        set(value) { field = value; invalidate() }

    var onMapTap: ((Float, Float) -> Unit)? = null

    private val gesture = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onMapTap?.invoke(e.x / width, e.y / height)
            return true
        }
    })

    private val primary by lazy { ContextCompat.getColor(context, R.color.primary) }
    private val forest by lazy { ContextCompat.getColor(context, R.color.forest) }
    private val sage by lazy { ContextCompat.getColor(context, R.color.sage) }
    private val white by lazy { ContextCompat.getColor(context, R.color.white) }
    private val border by lazy { ContextCompat.getColor(context, R.color.border) }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val handled = gesture.onTouchEvent(event)
        return handled || super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        MapRenderer.draw(canvas, w, h, style, mapSeed)

        if (polygonMode && routePoints.size >= 3) drawPolygon(canvas, w, h)
        else if (routePoints.size >= 2) drawRoute(canvas, w, h)

        startPoint?.let { drawStart(canvas, it, w, h) }
        endPoint?.let { drawEnd(canvas, it, w, h) }
        parkingPoint?.let { drawParking(canvas, it, w, h) }
        currentPoint?.let { drawCurrent(canvas, it, w, h) }
    }

    private fun px(p: Pair<Float, Float>, w: Float, h: Float) = p.first * w to p.second * h

    private fun drawRoute(canvas: Canvas, w: Float, h: Float) {
        val path = Path()
        routePoints.forEachIndexed { i, p ->
            val (x, y) = px(p, w, h)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        // soft sage casing under the emerald line
        strokePaint.color = Color.argb(80, 0x83, 0xB9, 0x9A)
        strokePaint.strokeWidth = w * 0.036f
        canvas.drawPath(path, strokePaint)
        strokePaint.color = white
        strokePaint.strokeWidth = w * 0.026f
        canvas.drawPath(path, strokePaint)
        strokePaint.color = primary
        strokePaint.strokeWidth = w * 0.014f
        canvas.drawPath(path, strokePaint)
    }

    private fun drawPolygon(canvas: Canvas, w: Float, h: Float) {
        val path = Path()
        routePoints.forEachIndexed { i, p ->
            val (x, y) = px(p, w, h)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        fillPaint.color = Color.argb(96, 0x83, 0xB9, 0x9A)
        canvas.drawPath(path, fillPaint)
        strokePaint.color = primary
        strokePaint.strokeWidth = w * 0.005f
        canvas.drawPath(path, strokePaint)

        val r = w * 0.014f
        routePoints.forEach { p ->
            val (x, y) = px(p, w, h)
            fillPaint.color = white
            canvas.drawCircle(x, y, r, fillPaint)
            strokePaint.color = primary
            strokePaint.strokeWidth = w * 0.005f
            canvas.drawCircle(x, y, r, strokePaint)
        }
    }

    private fun drawCurrent(canvas: Canvas, p: Pair<Float, Float>, w: Float, h: Float) {
        val (x, y) = px(p, w, h)
        // accuracy ring scales with reported accuracy, capped for sanity
        val ring = (accuracyMeters.coerceIn(5f, 120f) / 120f) * w * 0.22f + w * 0.05f
        fillPaint.color = Color.argb(28, 0x23, 0x6B, 0x4A)
        canvas.drawCircle(x, y, ring, fillPaint)
        strokePaint.color = Color.argb(80, 0x23, 0x6B, 0x4A)
        strokePaint.strokeWidth = 2f
        strokePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f)
        canvas.drawCircle(x, y, ring, strokePaint)
        strokePaint.pathEffect = null
        fillPaint.color = white
        canvas.drawCircle(x, y, w * 0.038f, fillPaint)
        fillPaint.color = primary
        canvas.drawCircle(x, y, w * 0.028f, fillPaint)
        fillPaint.color = Color.argb(140, 0xFF, 0xFF, 0xFF)
        canvas.drawCircle(x - w * 0.008f, y - w * 0.008f, w * 0.009f, fillPaint)
    }

    private fun drawParking(canvas: Canvas, p: Pair<Float, Float>, w: Float, h: Float) {
        val (x, y) = px(p, w, h)
        val size = w * 0.11f
        fillPaint.color = Color.argb(48, 0x17, 0x4B, 0x35)
        canvas.drawOval(
            x - size * 0.45f, y + size * 0.62f,
            x + size * 0.45f, y + size * 0.86f, fillPaint
        )
        val pin = Path().apply {
            moveTo(x, y + size * 0.7f)
            cubicTo(x - size * 0.2f, y + size * 0.4f, x - size * 0.5f, y + size * 0.2f, x - size * 0.5f, y - size * 0.1f)
            arcTo(android.graphics.RectF(x - size * 0.5f, y - size * 0.75f, x + size * 0.5f, y + size * 0.35f), 180f, 180f, true)
            cubicTo(x + size * 0.5f, y + size * 0.2f, x + size * 0.2f, y + size * 0.4f, x, y + size * 0.7f)
            close()
        }
        fillPaint.color = forest
        canvas.drawPath(pin, fillPaint)
        fillPaint.color = primary
        canvas.drawCircle(x, y - size * 0.2f, size * 0.33f, fillPaint)
        textPaint.color = white
        textPaint.textSize = size * 0.44f
        val fm = textPaint.fontMetrics
        canvas.drawText("P", x, y - size * 0.2f - (fm.ascent + fm.descent) / 2f, textPaint)
    }

    private fun drawStart(canvas: Canvas, p: Pair<Float, Float>, w: Float, h: Float) {
        val (x, y) = px(p, w, h)
        fillPaint.color = white
        canvas.drawCircle(x, y, w * 0.03f, fillPaint)
        fillPaint.color = primary
        canvas.drawCircle(x, y, w * 0.02f, fillPaint)
    }

    private fun drawEnd(canvas: Canvas, p: Pair<Float, Float>, w: Float, h: Float) {
        val (x, y) = px(p, w, h)
        val size = w * 0.1f
        val pin = Path().apply {
            moveTo(x, y + size * 0.65f)
            cubicTo(x - size * 0.18f, y + size * 0.35f, x - size * 0.45f, y + size * 0.15f, x - size * 0.45f, y - size * 0.15f)
            arcTo(android.graphics.RectF(x - size * 0.45f, y - size * 0.72f, x + size * 0.45f, y + size * 0.28f), 180f, 180f, true)
            cubicTo(x + size * 0.45f, y + size * 0.15f, x + size * 0.18f, y + size * 0.35f, x, y + size * 0.65f)
            close()
        }
        fillPaint.color = forest
        canvas.drawPath(pin, fillPaint)
        fillPaint.color = white
        val flagL = x - size * 0.14f
        canvas.drawRect(flagL - size * 0.03f, y - size * 0.45f, flagL + size * 0.03f, y - size * 0.02f, fillPaint)
        val flag = Path().apply {
            moveTo(flagL, y - size * 0.44f)
            lineTo(flagL + size * 0.3f, y - size * 0.33f)
            lineTo(flagL, y - size * 0.22f)
            close()
        }
        canvas.drawPath(flag, fillPaint)
    }

    companion object {
        /**
         * Renders this map to a bitmap — used by the stamp renderer to embed
         * a live mini-map inside stamps.
         */
        fun renderMiniMap(
            context: Context,
            sizePx: Int,
            style: MapRenderer.Style = MapRenderer.Style.STREET,
            center: Pair<Float, Float> = 0.5f to 0.5f,
            seed: Int = 7
        ): Bitmap {
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            MapRenderer.draw(canvas, sizePx.toFloat(), sizePx.toFloat(), style, seed)
            // center pin
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val x = center.first * sizePx
            val y = center.second * sizePx
            val s = sizePx * 0.16f
            paint.color = ContextCompat.getColor(context, R.color.primary)
            val path = Path().apply {
                moveTo(x, y + s * 0.7f)
                cubicTo(x - s * 0.2f, y + s * 0.4f, x - s * 0.5f, y + s * 0.2f, x - s * 0.5f, y - s * 0.1f)
                arcTo(android.graphics.RectF(x - s * 0.5f, y - s * 0.75f, x + s * 0.5f, y + s * 0.35f), 180f, 180f, true)
                cubicTo(x + s * 0.5f, y + s * 0.2f, x + s * 0.2f, y + s * 0.4f, x, y + s * 0.7f)
                close()
            }
            paint.style = Paint.Style.FILL
            canvas.drawPath(path, paint)
            paint.color = Color.WHITE
            canvas.drawCircle(x, y - s * 0.2f, s * 0.2f, paint)
            return bitmap
        }
    }
}
