package com.alphaxk.chessmate

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.concurrent.thread

class StockfishEngine(private val context: Context) {
    private var process: Process? = null
    private var writer: OutputStreamWriter? = null
    private var reader: BufferedReader? = null

    @Volatile private var bestListener: ((String) -> Unit)? = null
    @Volatile private var lineListener: ((String) -> Unit)? = null

    private fun ensureBinary(): File {
        val dst = File(context.filesDir, "stockfish")
        if (!dst.exists() || dst.length() == 0L) {
            context.assets.open("stockfish").use { input ->
                dst.outputStream().use { out -> input.copyTo(out) }
            }
            dst.setExecutable(true, false)
        }
        return dst
    }

    fun start(onReady: () -> Unit) {
        thread(name = "stockfish-boot") {
            val bin = ensureBinary()
            val p = ProcessBuilder(bin.absolutePath).redirectErrorStream(true).start()
            process = p
            writer = OutputStreamWriter(p.outputStream).also {
                it.write("uci\n"); it.flush()
                it.write("isready\n"); it.flush()
            }
            reader = BufferedReader(InputStreamReader(p.inputStream))
            var readyFired = false
            while (true) {
                val line = reader?.readLine() ?: break
                if (!readyFired && line == "readyok") {
                    readyFired = true
                    context.mainExecutor.execute { onReady() }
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

    fun stop() {
        try { writer?.write("quit\n"); writer?.flush() } catch (_: Exception) {}
        process?.destroy()
    }
}
