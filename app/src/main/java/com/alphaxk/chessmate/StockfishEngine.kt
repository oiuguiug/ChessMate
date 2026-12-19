package com.alphaxk.chessmate

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.concurrent.thread

class StockfishEngine(private val context: Context, private val binaryName: String = "libstockfish.so") {
    private var process: Process? = null
    private var writer: OutputStreamWriter? = null
    private var reader: BufferedReader? = null

    @Volatile private var bestListener: ((String) -> Unit)? = null
    @Volatile private var lineListener: ((String) -> Unit)? = null

    private fun ensureWeights(): File? {
        if (!binaryName.contains("lc0")) return null
        val dst = File(context.filesDir, "lc0-net.pb.gz")
        if (!dst.exists() || dst.length() == 0L) {
            context.assets.open("lc0-net.pb.gz").use { input ->
                dst.outputStream().use { out -> input.copyTo(out) }
            }
        }
        return dst
    }

    private fun binaryFile(): File {
        return File(context.applicationInfo.nativeLibraryDir, binaryName)
    }

    fun start(onReady: () -> Unit) {
        thread(name = "engine-boot") {
            val bin = binaryFile()
            val args = mutableListOf(bin.absolutePath)
            if (binaryName.contains("lc0")) {
                ensureWeights()?.let {
                    args.add("--weights=${it.absolutePath}")
                    args.add("--backend=eigen")
                    args.add("--threads=2")
                }
            }
            val pb = ProcessBuilder(args).redirectErrorStream(true)
            pb.environment()["LD_LIBRARY_PATH"] = context.applicationInfo.nativeLibraryDir
            val p = pb.start()
            process = p
            writer = OutputStreamWriter(p.outputStream).also {
                it.write("uci\n"); it.flush()
                it.write("isready\n"); it.flush()
            }
            reader = BufferedReader(InputStreamReader(p.inputStream))
            var readyFired = false
            while (true) {
                val line = reader?.readLine() ?: break
                if (!readyFired && (line == "readyok" || line.contains("readyok"))) {
                    readyFired = true
                    android.os.Handler(android.os.Looper.getMainLooper()).post { onReady() }
                    continue
                }
                lineListener?.invoke(line)
                if (line.startsWith("bestmove ")) {
                    val mv = line.split(" ").getOrNull(1) ?: ""
                    bestListener?.invoke(mv)
                }
            }
        }
    }

    fun analyze(fen: String, depth: Int, onLine: (String) -> Unit, onBest: (String) -> Unit) {
        lineListener = onLine
        bestListener = onBest
        val w = writer ?: return
        w.write("stop\n"); w.flush()
        w.write("position fen $fen\n"); w.flush()
        w.write("go depth $depth\n"); w.flush()
    }

    fun sendCommand(cmd: String) {
        try { writer?.write("$cmd\n"); writer?.flush() } catch (_: Exception) {}
    }

    fun stop() {
        try { writer?.write("quit\n"); writer?.flush() } catch (_: Exception) {}
        process?.destroy()
    }
}
