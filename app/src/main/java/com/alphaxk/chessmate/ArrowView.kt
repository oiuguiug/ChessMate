package com.alphaxk.chessmate

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class ArrowView(context: Context) : View(context) {
    private var startX = 0f; private var startY = 0f
    private var endX = 0f; private var endY = 0f
    private var visibleFlag = false

    fun showArrow(x1: Float, y1: Float, x2: Float, y2: Float) {
        startX = x1; startY = y1; endX = x2; endY = y2; visibleFlag = true
        invalidate()
    }
    fun clear() { visibleFlag = false; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!visibleFlag) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2ECC71")
            strokeWidth = 16f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(startX, startY, endX, endY, paint)
        val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
        val head = 42f
        val a = Math.PI / 6.0
        val x3 = (endX - head * cos(angle - a)).toFloat()
        val y3 = (endY - head * sin(angle - a)).toFloat()
        val x4 = (endX - head * cos(angle + a)).toFloat()
        val y4 = (endY - head * sin(angle + a)).toFloat()
        val path = Path()
        path.moveTo(x3, y3); path.lineTo(endX, endY); path.lineTo(x4, y4)
        canvas.drawPath(path, paint)
        // glowing circle at source
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CC2ECC71"); style = Paint.Style.FILL
        }
        canvas.drawCircle(startX, startY, 20f, dot)
    }
}
