package com.alphaxk.chessmate

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.abs

object BoardScanner {
    data class Result(val fen: String, val preview: Bitmap?)

    fun scan(source: Bitmap): Result {
        val rgba = Mat()
        Utils.bitmapToMat(source, rgba)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
        val edges = Mat()
        Imgproc.Canny(gray, edges, 50.0, 150.0)
        Imgproc.dilate(edges, edges, Mat(), Point(-1.0, -1.0), 1)
        val contours = ArrayList<MatOfPoint>()
        Imgproc.findContours(edges, contours, Mat(), Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        var bestQuad: MatOfPoint2f? = null
        var maxArea = 0.0
        for (c in contours) {
            val approx = MatOfPoint2f()
            val peri = Imgproc.arcLength(MatOfPoint2f(*c.toArray()), true)
            Imgproc.approxPolyDP(MatOfPoint2f(*c.toArray()), approx, 0.02 * peri, true)
            if (approx.total() == 4L) {
                val area = Imgproc.contourArea(approx)
                if (area > maxArea) { maxArea = area; bestQuad = approx }
            }
        }
        if (bestQuad == null) return Result("8/8/8/8/8/8/8/8 w - - 0 1", null)

        val pts = bestQuad.toArray().sortedWith(compareBy({ it.x + it.y }))
        val tl = pts[0]
        val br = pts[3]
        val tr = pts[1]
        val bl = pts[2]

        val src = MatOfPoint2f(tl, tr, br, bl)
        val dst = MatOfPoint2f(Point(0.0, 0.0), Point(400.0, 0.0), Point(400.0, 400.0), Point(0.0, 400.0))
        val M = Imgproc.getPerspectiveTransform(src, dst)
        val warped = Mat()
        Imgproc.warpPerspective(rgba, warped, M, Size(400.0, 400.0))

        val cell = 50
        val rows = mutableListOf<String>()
        for (r in 0..7) {
            var empty = 0
            val rowStr = StringBuilder()
            for (c in 0..7) {
                val roi = warped.submat(r * cell + 10, (r + 1) * cell - 10, c * cell + 10, (c + 1) * cell - 10)
                val g = Mat()
                Imgproc.cvtColor(roi, g, Imgproc.COLOR_RGBA2GRAY)
                val mean = Core.mean(g).`val`[0]
                val sq = Mat()
                Core.multiply(g, Scalar(1.0), sq)
                val meanSq = Core.mean(sq).`val`[0]
                val std = kotlin.math.sqrt(abs(meanSq - mean * mean))
                val occupied = std > 16.0
                if (occupied) {
                    if (empty > 0) { rowStr.append(empty); empty = 0 }
                    rowStr.append(if (mean > 110) "P" else "p")
                } else {
                    empty++
                }
            }
            if (empty > 0) rowStr.append(empty)
            rows.add(rowStr.toString())
        }
        val preview = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(warped, preview)
        return Result(rows.joinToString("/") + " w KQkq - 0 1", preview)
    }
}
