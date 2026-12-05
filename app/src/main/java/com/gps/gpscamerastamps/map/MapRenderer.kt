package com.gps.gpscamerastamps.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.random.Random

/**
 * Procedural cartography painter. Draws a believable street grid (or satellite
 * parcels) into any canvas at any size — the same engine backs the full-screen
 * maps and the tiny thumbnails inside GPS stamps, keeping them visually identical.
 */
object MapRenderer {

    enum class Style { STREET, SATELLITE }

    private const val LAND = 0xFFEBF1EA.toInt()
    private const val BLOCK = 0xFFF5F8F3.toInt()
    private const val ROAD_CASE = 0xFFE1E7DF.toInt()
    private const val ROAD = 0xFFFFFFFF.toInt()
    private const val PARK = 0xFFD8E8D5.toInt()
    private const val TREE_A = 0xFF9FC79B.toInt()
    private const val TREE_B = 0xFF8BBA89.toInt()
    private const val LABEL = 0xFF8D9B93.toInt()

    private val satParcels = intArrayOf(
        0xFF8FB084.toInt(), 0xFFA2BC93.toInt(), 0xFFB5C9A0.toInt(),
        0xFF7FA075.toInt(), 0xFFC1D2AB.toInt()
    )
    private const val SAT_TRACK = 0xFFCDBE9C.toInt()
    private const val SAT_WATER = 0xFFB7D0C8.toInt()
    private const val SAT_ROOF = 0xFFD3CAB4.toInt()

    fun draw(canvas: Canvas, w: Float, h: Float, style: Style, seed: Int = 7) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (style) {
            Style.STREET -> drawStreet(canvas, w, h, seed, paint)
            Style.SATELLITE -> drawSatellite(canvas, w, h, seed, paint)
        }
    }

    /** Emits a deterministic rotation angle so each map instance looks distinct. */
    fun seedAngle(seed: Int): Float = (Random(seed).nextInt(-10, 3)).toFloat()

    private fun drawStreet(canvas: Canvas, w: Float, h: Float, seed: Int, paint: Paint) {
        val random = Random(seed.toLong())
        canvas.save()
        canvas.rotate(seedAngle(seed), w / 2f, h / 2f)
        val over = maxOf(w, h) * 1.6f

        paint.style = Paint.Style.FILL
        paint.color = LAND
        canvas.drawRect(-over, -over, w + over, h + over, paint)

        // Road lattice
        val vx = mutableListOf<Float>()
        val hy = mutableListOf<Float>()
        var x = -over / 2f
        while (x < w + over / 2f) { vx.add(x); x += w * 0.19f + random.nextFloat() * w * 0.12f }
        var y = -over / 2f
        while (y < h + over / 2f) { hy.add(y); y += h * 0.17f + random.nextFloat() * h * 0.11f }

        // Blocks between roads
        for (i in 0 until vx.size - 1) {
            for (j in 0 until hy.size - 1) {
                val l = vx[i] + 6f; val t = hy[j] + 6f
                val r = vx[i + 1] - 6f; val b = hy[j + 1] - 6f
                if (r - l < 18f || b - t < 18f) continue
                val kind = random.nextInt(100)
                when {
                    kind < 14 -> { // park with tree clusters
                        paint.color = PARK
                        canvas.drawRoundRect(l, t, r, b, 8f, 8f, paint)
                        paint.color = TREE_A
                        val trees = random.nextInt(6, 13)
                        repeat(trees) {
                            val tx = l + 10f + random.nextFloat() * (r - l - 20f)
                            val ty = t + 10f + random.nextFloat() * (b - t - 20f)
                            paint.color = if (random.nextBoolean()) TREE_A else TREE_B
                            canvas.drawCircle(tx, ty, 3.5f + random.nextFloat() * 3f, paint)
                        }
                    }
                    kind < 24 -> { // plaza dots
                        paint.color = 0xFFF1F4EF.toInt()
                        canvas.drawRoundRect(l, t, r, b, 6f, 6f, paint)
                        paint.color = 0xFFDDE4DB.toInt()
                        repeat(10) {
                            canvas.drawCircle(
                                l + 8f + random.nextFloat() * (r - l - 16f),
                                t + 8f + random.nextFloat() * (b - t - 16f), 1.3f, paint
                            )
                        }
                    }
                    else -> { // ordinary city blocks with building footprints
                        paint.color = BLOCK
                        canvas.drawRoundRect(l, t, r, b, 4f, 4f, paint)
                        if (random.nextBoolean()) {
                            paint.color = 0xFFE7ECE5.toInt()
                            val inset = 4f + random.nextFloat() * 4f
                            canvas.drawRoundRect(l + inset, t + inset, r - inset, b - inset, 3f, 3f, paint)
                        }
                    }
                }
            }
        }

        // Casings then road tops for clean intersections
        paint.strokeCap = Paint.Cap.ROUND
        vx.forEachIndexed { i, cx ->
            val major = i % 3 == 1
            val width = if (major) w * 0.028f else w * 0.015f
            paint.color = ROAD_CASE; paint.strokeWidth = width + 5f
            canvas.drawLine(cx, -over, cx, h + over, paint)
        }
        hy.forEachIndexed { j, cy ->
            val major = j % 3 == 2
            val width = if (major) w * 0.028f else w * 0.015f
            paint.color = ROAD_CASE; paint.strokeWidth = width + 5f
            canvas.drawLine(-over, cy, w + over, cy, paint)
        }
        paint.strokeWidth = 1f
        vx.forEachIndexed { i, cx ->
            val width = if (i % 3 == 1) w * 0.028f else w * 0.015f
            paint.color = ROAD; paint.strokeWidth = width
            canvas.drawLine(cx, -over, cx, h + over, paint)
        }
        hy.forEachIndexed { j, cy ->
            val width = if (j % 3 == 2) w * 0.028f else w * 0.015f
            paint.color = ROAD; paint.strokeWidth = width
            canvas.drawLine(-over, cy, w + over, cy, paint)
        }

        // Street labels along two of the roads (only when legible)
        if (w > 220f) {
            paint.color = LABEL
            paint.textSize = 9f * (w / 360f).coerceAtMost(1.6f)
            paint.textAlign = Paint.Align.LEFT
            if (hy.size > 2) canvas.drawText("MAIN STREET", vx.getOrElse(1) { 20f } + 14f, hy[1] + 3f, paint)
            if (vx.size > 3) {
                canvas.save()
                canvas.rotate(90f, vx[2] + 3f, (hy.getOrElse(2) { h / 2f }) + 40f)
                canvas.drawText("OAK AVENUE", vx[2] + 3f, (hy.getOrElse(2) { h / 2f }) + 40f, paint)
                canvas.restore()
            }
        }
        canvas.restore()
    }

    private fun drawSatellite(canvas: Canvas, w: Float, h: Float, seed: Int, paint: Paint) {
        val random = Random(seed.toLong())
        canvas.save()
        canvas.rotate(seedAngle(seed), w / 2f, h / 2f)
        val over = maxOf(w, h) * 1.6f
        var pw : Float = 0F
        paint.style = Paint.Style.FILL
        paint.color = satParcels[0]
        canvas.drawRect(-over, -over, w + over, h + over, paint)

        var y = -over / 2f
        while (y < h + over / 2f) {
            var x = -over / 2f
            while (x < w + over / 2f) {
                 pw = w * 0.2f + random.nextFloat() * w * 0.16f
                val ph = h * 0.16f + random.nextFloat() * h * 0.14f
                val color = satParcels[random.nextInt(satParcels.size)]
                canvas.save()
                canvas.rotate((random.nextInt(-5, 6)).toFloat(), x + pw / 2f, y + ph / 2f)
                paint.color = color
                canvas.drawRect(x, y, x + pw, y + ph, paint)
                // furrow texture
                paint.color = Color.argb(26, 0, 0, 0)
                paint.strokeWidth = 2.2f
                val rows = random.nextInt(2, 6)
                for (r in 1..rows) {
                    val fy = y + ph * r / (rows + 1f)
                    canvas.drawLine(x, fy, x + pw, fy, paint)
                }
                canvas.restore()
                x += pw
            }
            y += pw
        }

        // Tree clusters
        repeat(6) {
            val cx = random.nextFloat() * w
            val cy = random.nextFloat() * h
            repeat(random.nextInt(4, 10)) {
                val ox = cx + (random.nextFloat() - 0.5f) * w * 0.12f
                val oy = cy + (random.nextFloat() - 0.5f) * h * 0.1f
                paint.color = if (random.nextBoolean()) 0xFF5F8757.toInt() else 0xFF527A4C.toInt()
                canvas.drawCircle(ox, oy, 4f + random.nextFloat() * 4f, paint)
            }
        }

        // Dirt track
        val track = Path().apply {
            moveTo(-20f, h * 0.74f)
            cubicTo(w * 0.3f, h * 0.62f, w * 0.6f, h * 0.86f, w + 20f, h * 0.66f)
        }
        paint.style = Paint.Style.STROKE
        paint.color = SAT_TRACK
        paint.strokeWidth = 6f
        canvas.drawPath(track, paint)

        // Pond
        paint.style = Paint.Style.FILL
        paint.color = SAT_WATER
        canvas.drawOval(RectF(w * 0.7f, h * 0.12f, w * 0.84f, h * 0.22f), paint)

        // Roof structures
        paint.color = SAT_ROOF
        canvas.drawRect(w * 0.12f, h * 0.18f, w * 0.12f + 34f, h * 0.18f + 24f, paint)
        paint.color = 0xFFBFB59C.toInt()
        canvas.drawRect(w * 0.12f, h * 0.18f - 4f, w * 0.12f + 38f, h * 0.18f + 4f, paint)
        canvas.restore()
    }
}
