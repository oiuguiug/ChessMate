package com.alphaxk.chessmate

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var engine: StockfishEngine
    private lateinit var fenInput: EditText
    private lateinit var bestMoveText: TextView
    private lateinit var statusText: TextView
    private lateinit var logText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        fenInput = findViewById(R.id.fenInput)
        bestMoveText = findViewById(R.id.bestMoveText)
        statusText = findViewById(R.id.statusText)
        logText = findViewById(R.id.logText)

        fenInput.setText("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")

        val analyzeBtn = findViewById<Button>(R.id.analyzeBtn)
        val defaultBtn = findViewById<Button>(R.id.defaultBtn)

        engine = StockfishEngine(this)
        engine.start {
            statusText.text = "Engine ready"
        }

        analyzeBtn.setOnClickListener {
            val fen = fenInput.text.toString().trim()
            if (fen.isEmpty()) {
                statusText.text = "FEN kosong"
                return@setOnClickListener
            }
            statusText.text = "Analyzing…"
            bestMoveText.text = "Best move: …"
            logText.text = ""
            engine.analyze(
                fen = fen,
                depth = 14,
                onLine = { line ->
                    runOnUiThread {
                        if (line.startsWith("info ") && line.contains(" pv ")) {
                            logText.append("$line\n")
                        }
                    }
                },
                onBest = { mv ->
                    runOnUiThread {
                        bestMoveText.text = "Best move: $mv"
                        statusText.text = "Done"
                    }
                }
            )
        }

        defaultBtn.setOnClickListener {
            fenInput.setText("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        engine.stop()
    }
}
