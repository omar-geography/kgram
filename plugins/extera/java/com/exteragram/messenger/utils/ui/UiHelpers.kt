package com.exteragram.messenger.utils.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import org.telegram.messenger.AndroidUtilities

object UIUtil {
    @JvmStatic
    fun runOnUIThread(runnable: Runnable) = AndroidUtilities.runOnUIThread(runnable)
}

object ChatHeaderUiHelper {
    @JvmStatic
    fun setup(vararg args: Any?) {}
}

class AddButtonDrawable(context: Context, color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = AndroidUtilities.dp(2f).toFloat()
        strokeCap = Paint.Cap.ROUND
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val cx = b.centerX().toFloat()
        val cy = b.centerY().toFloat()
        val r = minOf(b.width(), b.height()) * 0.28f
        canvas.drawLine(cx - r, cy, cx + r, cy, paint)
        canvas.drawLine(cx, cy - r, cx, cy + r, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
