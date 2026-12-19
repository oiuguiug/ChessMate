package com.alphaxk.chessmate

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import org.opencv.android.OpenCVLoader

class MainActivity : AppCompatActivity() {
    private var engine: StockfishEngine? = null
    private lateinit var fenInput: EditText
    private lateinit var bestMoveText: TextView
    private lateinit var statusText: TextView
    private lateinit var logText: TextView
    private lateinit var preview: ImageView
    private lateinit var spinner: Spinner

    private val engines = listOf(
        "Stockfish 17" to "libstockfish.so",
        "Berserk" to "libberserk.so",
        "Ethereal" to "libethereal.so",
        "Leela Chess Zero" to "liblc0.so"
    )

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        try {
            val bmp = MediaStore.Images.Media.getBitmap(contentResolver, uri)
            val res = BoardScanner.scan(bmp)
            fenInput.setText(res.fen)
            preview.setImageBitmap(res.preview ?: bmp)
            statusText.text = "OpenCV: تم استخراج FEN"
        } catch (e: Exception) {
            statusText.text = "Scan error: ${e.message}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        OpenCVLoader.initLocal()

        fenInput = findViewById(R.id.fenInput)
        bestMoveText = findViewById(R.id.bestMoveText)
        statusText = findViewById(R.id.statusText)
        logText = findViewById(R.id.logText)
        preview = findViewById(R.id.boardPreview)
        spinner = findViewById(R.id.engineSpinner)

        fenInput.setText("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")

        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, engines.map { it.first })
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                engine?.stop()
                startEngine(engines[pos].second)
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }

        findViewById<Button>(R.id.analyzeBtn).setOnClickListener {
            val fen = fenInput.text.toString().trim()
            if (fen.isEmpty()) return@setOnClickListener
            statusText.text = "Analyzing…"
            bestMoveText.text = "Best move: …"
            logText.text = ""
            engine?.analyze(fen, 14, { line ->
                runOnUiThread { if (line.startsWith("info ") && line.contains(" pv ")) logText.append("$line\n") }
            }, { mv ->
                runOnUiThread { bestMoveText.text = "Best move: $mv"; statusText.text = "Done" }
            })
        }

        findViewById<Button>(R.id.defaultBtn).setOnClickListener {
            fenInput.setText("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        }

        findViewById<Button>(R.id.scanBtn).setOnClickListener { pickImage.launch("image/*") }

        startEngine(engines[0].second)
    }

    private fun startEngine(bin: String) {
        statusText.text = "Starting $bin…"
        engine = StockfishEngine(this, bin)
        engine?.start { runOnUiThread { statusText.text = "Ready: $bin" } }
    }

    override fun onDestroy() {
        super.onDestroy()
        engine?.stop()
    }
}
