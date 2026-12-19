package com.alphaxk.chessmate

import android.graphics.*
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

object PieceClassifier {
    private const val TS = 96
    private val templates: Map<Char, Mat> by lazy {
        mapOf(
            'K' to renderTemplate("♚"), 'Q' to renderTemplate("♛"),
            'R' to renderTemplate("♜"), 'B' to renderTemplate("♝"),
            'N' to renderTemplate("♞"), 'P' to renderTemplate("♟")
        )
    }

    private fun renderTemplate(glyph: String): Mat {
        val bmp = Bitmap.createBitmap(TS, TS, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = TS * 0.92f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("serif", Typeface.BOLD)
        }
        c.drawText(glyph, TS / 2f, TS * 0.86f, p)
        val m = Mat(); Utils.bitmapToMat(bmp, m)
        val g = Mat(); Imgproc.cvtColor(m, g, Imgproc.COLOR_RGBA2GRAY)
        return g
    }

    fun classify(cell: Mat): Char {
        val h = cell.rows(); val w = cell.cols()

        // Estimate BG from corners
        val cs = listOf(
            cell.get(6, 6), cell.get(6, w - 7),
            cell.get(h - 7, 6), cell.get(h - 7, w - 7)
        )
        val bgB = cs.map { it[0] }.average()
        val bgG = cs.map { it[1] }.average()
        val bgR = cs.map { it[2] }.average()

        // Build ink mask + brightness
        var ink = 0; var sumR = 0.0; var sumG = 0.0; var sumB = 0.0
        val mask = Mat(h, w, org.opencv.core.CvType.CV_8UC1, org.opencv.core.Scalar(0.0))
        for (y in 0 until h) {
            for (x in 0 until w) {
                val px = cell.get(y, x)
                val d = abs(px[0] - bgB) + abs(px[1] - bgG) + abs(px[2] - bgR)
                if (d > 90.0) {
                    ink++
                    sumB += px[0]; sumG += px[1]; sumR += px[2]
                    mask.put(y, x, 255.0)
                }
            }
        }
        if (ink.toDouble() / (h * w) < 0.05) return '.'

        val bright = (sumR + sumG + sumB) / (3.0 * ink)
        val isWhite = bright > 145.0

        // Template match on ink mask
        var best = -1.0; var bestChar: Char = 'P'
        for ((ch, tmpl) in templates) {
            val rt = Mat()
            Imgproc.resize(tmpl, rt, Size(w.toDouble(), h.toDouble()))
            val res = Mat()
            Imgproc.matchTemplate(mask, rt, res, Imgproc.TM_CCOEFF_NORMED)
            val mv = Core.minMaxLoc(res).maxVal
            if (mv > best) { best = mv; bestChar = ch }
        }
        return if (isWhite) bestChar else bestChar.lowercaseChar()
    }
}
