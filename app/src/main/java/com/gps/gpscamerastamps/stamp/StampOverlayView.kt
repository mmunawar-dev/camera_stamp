package com.gps.gpscamerastamps.stamp

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.gps.gpscamerastamps.data.StampConfig
import com.gps.gpscamerastamps.data.StampData

/**
 * Transparent view that draws a live GPS stamp on top of the camera preview
 * (and reuses the exact same renderer for the editor). Attach it as the last
 * child above the [androidx.camera.view.PreviewView].
 */
class StampOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var config: StampConfig = StampConfig()
        set(value) { field = value; invalidate() }

    var data: StampData = StampData(null, null, null, null)
        set(value) { field = value; invalidate() }

    var stampEnabled: Boolean = true
        set(value) { field = value; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!stampEnabled) return
        if (width <= 0 || height <= 0) return
        StampRenderer.draw(canvas, width.toFloat(), config, data, context)
    }
}
