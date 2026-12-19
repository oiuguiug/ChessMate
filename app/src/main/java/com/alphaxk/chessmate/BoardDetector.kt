package com.alphaxk.chessmate

import android.graphics.Bitmap
import android.graphics.Rect
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc

object BoardDetector {
    data class Result(val fen: String, val boardRect: Rect)

    fun detect(screen: Bitmap): Result? {
        val rgba = Mat(); Utils.bitmapToMat(screen, rgba)
        val gray = Mat(); Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
        val edges = Mat(); Imgproc.Canny(gray, edges, 50.0, 150.0)
        Imgproc.dilate(edges, edges, Mat(), Point(-1.0, -1.0), 1)

        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        var bestQuad: MatOfPoint2f? = null; var maxArea = 0.0
        val minArea = screen.width * screen.height * 0.10
        for (c in contours) {
            val pts = MatOfPoint2f(*c.toArray())
            val peri = Imgproc.arcLength(pts, true)
            val approx = MatOfPoint2f()
            Imgproc.approxPolyDP(pts, approx, 0.02 * peri, true)
            if (approx.total() == 4L) {
                val area = Imgproc.contourArea(approx)
                if (area > maxArea && area > minArea) { maxArea = area; bestQuad = approx }
            }
        }
        val quad = bestQuad ?: return null

        val arr = quad.toArray().toList()
        val tl = arr.minByOrNull { it.x + it.y }!!
        val br = arr.maxByOrNull { it.x + it.y }!!
        val tr = arr.maxByOrNull { it.x - it.y }!!
        val bl = arr.minByOrNull { it.x - it.y }!!

        val src = MatOfPoint2f(tl, tr, br, bl)
        val dst = MatOfPoint2f(Point(0.0, 0.0), Point(800.0, 0.0), Point(800.0, 800.0), Point(0.0, 800.0))
        val M = Imgproc.getPerspectiveTransform(src, dst)
        val warped = Mat()
        Imgproc.warpPerspective(rgba, warped, M, Size(800.0, 800.0))

        val cellSize = 100
        val rows = mutableListOf<String>()
        for (r in 0..7) {
            val sb = StringBuilder(); var empty = 0
            for (c in 0..7) {
                val cell = warped.submat(r * cellSize, (r + 1) * cellSize, c * cellSize, (c + 1) * cellSize)
                val piece = PieceClassifier.classify(cell)
                if (piece == '.') empty++
                else { if (empty > 0) { sb.append(empty); empty = 0 }; sb.append(piece) }
            }
            if (empty > 0) sb.append(empty)
            rows.add(sb.toString())
        }
        val rect = Rect(tl.x.toInt(), tl.y.toInt(), br.x.toInt(), br.y.toInt())
        return Result(rows.joinToString("/") + " w KQkq - 0 1", rect)
    }
}
