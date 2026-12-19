package com.alphaxk.chessmate

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs

object BoardDetector {
    data class Result(val fen: String, val boardRect: Rect)

    fun detect(screen: Bitmap): Result? {
        val w = screen.width
        val h = screen.height
        var bestScore = 0f
        var bestRect: Rect? = null

        val sizeRatios = listOf(0.95f, 0.9f, 0.85f, 0.8f, 0.75f, 0.7f, 0.65f, 0.6f, 0.55f)
        val topRatios = listOf(0.08f, 0.12f, 0.16f, 0.20f, 0.24f, 0.28f, 0.32f, 0.36f, 0.40f)
        for (sr in sizeRatios) {
            val side = (w * sr).toInt()
            val left = (w - side) / 2
            if (left < 0) continue
            for (tr in topRatios) {
                val top = (h * tr).toInt()
                if (top + side > h) continue
                val rect = Rect(left, top, left + side, top + side)
                val sc = checkerScore(screen, rect)
                if (sc > bestScore) { bestScore = sc; bestRect = rect }
            }
        }
        val rect = bestRect ?: return null
        if (bestScore < 0.55f) return null

        val cw = rect.width() / 8f
        val ch = rect.height() / 8f
        val rows = mutableListOf<String>()
        for (r in 0..7) {
            val sb = StringBuilder(); var empty = 0
            for (c in 0..7) {
                val x0 = (rect.left + c * cw).toInt()
                val y0 = (rect.top + r * ch).toInt()
                val x1 = (rect.left + (c + 1) * cw).toInt().coerceAtMost(w - 1)
                val y1 = (rect.top + (r + 1) * ch).toInt().coerceAtMost(h - 1)
                val piece = classifyCell(screen, x0, y0, x1, y1)
                if (piece == '.') empty++
                else { if (empty > 0) { sb.append(empty); empty = 0 }; sb.append(piece) }
            }
            if (empty > 0) sb.append(empty)
            rows.add(sb.toString())
        }
        return Result(rows.joinToString("/") + " w KQkq - 0 1", rect)
    }

    private fun checkerScore(bmp: Bitmap, rect: Rect): Float {
        val cw = rect.width() / 8f
        val ch = rect.height() / 8f
        var match = 0; var total = 0
        for (r in 0..7) for (c in 0..7) {
            val px = (rect.left + (c + 0.5f) * cw).toInt()
            val py = (rect.top + (r + 0.5f) * ch).toInt()
            if (px !in 0 until bmp.width || py !in 0 until bmp.height) continue
            val col = bmp.getPixel(px, py)
            val lum = (Color.red(col) + Color.green(col) + Color.blue(col)) / 3f
            val isLight = lum > 128f
            val expectLight = (r + c) % 2 == 0
            if (isLight == expectLight) match++
            total++
        }
        return if (total == 0) 0f else match.toFloat() / total
    }

    private fun classifyCell(bmp: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Char {
        val corners = listOf(
            bmp.getPixel((x0 + 6).coerceAtMost(bmp.width - 1), (y0 + 6).coerceAtMost(bmp.height - 1)),
            bmp.getPixel((x1 - 6).coerceAtLeast(0), (y0 + 6).coerceAtMost(bmp.height - 1)),
            bmp.getPixel((x0 + 6).coerceAtMost(bmp.width - 1), (y1 - 6).coerceAtLeast(0)),
            bmp.getPixel((x1 - 6).coerceAtLeast(0), (y1 - 6).coerceAtLeast(0))
        )
        val bgLum = corners.map { (Color.red(it) + Color.green(it) + Color.blue(it)) / 3f }.average()
        val mx = ((x1 - x0) * 0.15f).toInt()
        val my = ((y1 - y0) * 0.15f).toInt()
        var ink = 0; var total = 0; var sumLum = 0f
        for (yy in (y0 + my)..(y1 - my)) for (xx in (x0 + mx)..(x1 - mx)) {
            if (xx !in 0 until bmp.width || yy !in 0 until bmp.height) continue
            val col = bmp.getPixel(xx, yy)
            val lum = (Color.red(col) + Color.green(col) + Color.blue(col)) / 3f
            if (abs(lum - bgLum) > 45.0) { ink++; sumLum += lum }
            total++
        }
        if (total == 0 || ink.toFloat() / total < 0.08f) return '.'
        val avgInk = sumLum / ink
        return if (avgInk > 128f) 'P' else 'p'
    }
}
