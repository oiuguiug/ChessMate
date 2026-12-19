package com.alphaxk.chessmate

import android.app.*
import android.content.pm.ServiceInfo
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.concurrent.thread
import kotlin.math.max

class OverlayService : Service() {
    private lateinit var windowManager: WindowManager
    private lateinit var arrowView: ArrowView
    private lateinit var buttonView: TextView
    private lateinit var arrowParams: WindowManager.LayoutParams
    private lateinit var buttonParams: WindowManager.LayoutParams

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var engine: StockfishEngine? = null
    @Volatile private var engineReady = false
    @Volatile private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, buildNotification())
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        setupArrowOverlay()
        setupFloatingButton()

        engine = StockfishEngine(this, "libstockfish.so")
        engine?.start {
            engine?.sendCommand("setoption name Threads value 4")
            engine?.sendCommand("setoption name Hash value 256")
            engine?.sendCommand("setoption name MultiPV value 1")
            engineReady = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.let { i ->
            val rc = i.getIntExtra("resultCode", Activity.RESULT_CANCELED)
            val data = i.getParcelableExtra<Intent>("data")
            if (data != null) {
                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                projection = mpm.getMediaProjection(rc, data)
                projection?.registerCallback(object : MediaProjection.Callback() {
                    override fun onStop() { stopSelf() }
                }, null)
                setupVirtualDisplay()
            }
        }
        return START_STICKY
    }

    private fun setupArrowOverlay() {
        arrowView = ArrowView(this)
        arrowParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        arrowParams.gravity = Gravity.TOP or Gravity.START
        windowManager.addView(arrowView, arrowParams)
    }

    private fun setupFloatingButton() {
        buttonView = TextView(this).apply {
            text = "♞"
            textSize = 26f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.circle_bg)
            elevation = 12f
        }
        buttonParams = WindowManager.LayoutParams(
            140, 140,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        buttonParams.gravity = Gravity.TOP or Gravity.START
        buttonParams.x = 40; buttonParams.y = 400

        var initialX = 0; var initialY = 0
        var touchX = 0; var touchY = 0
        buttonView.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = buttonParams.x; initialY = buttonParams.y
                    touchX = ev.rawX.toInt(); touchY = ev.rawY.toInt(); true
                }
                MotionEvent.ACTION_MOVE -> {
                    buttonParams.x = initialX + (ev.rawX.toInt() - touchX)
                    buttonParams.y = initialY + (ev.rawY.toInt() - touchY)
                    windowManager.updateViewLayout(buttonView, buttonParams); true
                }
                MotionEvent.ACTION_UP -> {
                    val dx = kotlin.math.abs(ev.rawX.toInt() - touchX)
                    val dy = kotlin.math.abs(ev.rawY.toInt() - touchY)
                    if (dx < 8 && dy < 8) triggerAnalyze()
                    true
                }
                else -> false
            }
        }
        windowManager.addView(buttonView, buttonParams)
    }

    private fun setupVirtualDisplay() {
        val dm = resources.displayMetrics
        val w = dm.widthPixels; val h = dm.heightPixels; val d = dm.densityDpi
        imageReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        virtualDisplay = projection?.createVirtualDisplay(
            "ChessCapture", w, h, d,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface, null, null
        )
    }

    private fun triggerAnalyze() {
        if (!engineReady) { toast("Engine still loading…"); return }
        if (busy) return
        busy = true
        android.os.Handler(mainLooper).post { arrowView.clear() }
        thread(name = "capture") {
            try {
                Thread.sleep(60)
                val bmp = captureScreen()
                if (bmp == null) { toast("Capture failed"); busy = false; return@thread }
                val res = BoardDetector.detect(bmp)
                if (res == null) { toast("Papan tidak terdeteksi"); busy = false; return@thread }
                val pieces = res.fen.substringBefore(" ").replace("/", "").filter { it.isLetter() }
                if (pieces.length < 2) { toast("Papan kosong"); busy = false; return@thread }
                toast("FEN: ${res.fen.substringBefore(" ")}")
                val uciRegex = Regex("[a-h][1-8][a-h][1-8][qrbn]?")
                engine?.analyze(res.fen, 22, { _ -> }, { uci ->
                    android.os.Handler(mainLooper).post {
                        if (uciRegex.matches(uci)) {
                            drawMoveArrow(res.boardRect, uci)
                            toast("Best: $uci")
                        } else {
                            toast("Best: $uci (no move)")
                        }
                    }
                    busy = false
                })
            } catch (e: Exception) {
                toast("Err: ${e.message}"); busy = false
            }
        }.start()
    }

    private fun drawMoveArrow(rect: Rect, uci: String) {
        val cw = (rect.width()) / 8f
        val ch = (rect.height()) / 8f
        fun sq(s: String): Pair<Float, Float> {
            val file = s[0] - 'a'
            val rank = s[1] - '1'
            val col = file
            val row = 7 - rank
            return (rect.left + (col + 0.5f) * cw) to (rect.top + (row + 0.5f) * ch)
        }
        val (x1, y1) = sq(uci.substring(0, 2))
        val (x2, y2) = sq(uci.substring(2, 4))
        arrowView.showArrow(x1, y1, x2, y2)
    }

    private fun captureScreen(): Bitmap? {
        val reader = imageReader ?: return null
        var image: Image? = null
        var tries = 0
        while (image == null && tries < 5) {
            image = reader.acquireLatestImage()
            if (image == null) Thread.sleep(30)
            tries++
        }
        val img = image ?: return null
        try {
            val plane = img.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * img.width
            val bmpW = img.width + rowPadding / pixelStride
            val bmp = Bitmap.createBitmap(bmpW, img.height, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(bmp, 0, 0, img.width, img.height)
            val copy = cropped.copy(Bitmap.Config.ARGB_8888, false)
            bmp.recycle(); if (cropped != copy) cropped.recycle()
            return copy
        } finally {
            img.close()
        }
    }

    private fun buildNotification(): Notification {
        val ch = "chessmate"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(ch) == null) {
                nm.createNotificationChannel(NotificationChannel(ch, "ChessMate", NotificationManager.IMPORTANCE_LOW))
            }
        }
        return NotificationCompat.Builder(this, ch)
            .setContentTitle("ChessMate Overlay")
            .setContentText("Tap ♞ untuk analisa papan")
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setOngoing(true)
            .build()
    }

    private fun toast(s: String) {
        android.os.Handler(mainLooper).post {
            android.widget.Toast.makeText(applicationContext, s, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { windowManager.removeView(arrowView) } catch (_: Exception) {}
        try { windowManager.removeView(buttonView) } catch (_: Exception) {}
        virtualDisplay?.release(); imageReader?.close()
        projection?.stop()
        engine?.stop()
    }
}
