package com.forexai.analyzer

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.forexai.analyzer.databinding.ActivityMainBinding
import com.forexai.analyzer.models.TimeframeData
import com.forexai.analyzer.network.ApiService
import com.forexai.analyzer.utils.ApiKeyPrefs
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.CandleData
import com.github.mikephil.charting.data.CandleDataSet
import com.github.mikephil.charting.data.CandleEntry
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: ApiKeyPrefs
    private val apiService = ApiService()

    private var data10m: TimeframeData? = null
    private var data1h: TimeframeData? = null
    private var data4h: TimeframeData? = null
    private var currentChartTf: String = "10min"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = ApiKeyPrefs(this)
        setupChartAppearance()
        setupListeners()

        if (prefs.twelveDataKey.isEmpty() || prefs.geminiKey.isEmpty()) {
            showApiKeyDialog()
        }
    }

    private fun setupListeners() {
        binding.btnSettings.setOnClickListener { showApiKeyDialog() }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_analysis -> {
                    binding.layoutAnalysisTab.visibility = View.VISIBLE
                    binding.layoutChartTab.visibility = View.GONE
                    true
                }
                R.id.nav_chart -> {
                    binding.layoutAnalysisTab.visibility = View.GONE
                    binding.layoutChartTab.visibility = View.VISIBLE
                    renderSelectedChart()
                    true
                }
                else -> false
            }
        }

        binding.btnRunAnalysis.setOnClickListener { runFullAnalysis() }
        binding.btnSendChat.setOnClickListener { sendCustomFollowUp() }

        binding.btnChart10m.setOnClickListener { switchChartTf("10min") }
        binding.btnChart1h.setOnClickListener { switchChartTf("1h") }
        binding.btnChart4h.setOnClickListener { switchChartTf("4h") }
        binding.btnRefreshChart.setOnClickListener { fetchChartOnly() }
    }

    private fun showApiKeyDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_api_keys, null)
        val etTwelve = view.findViewById<TextInputEditText>(R.id.etTwelveKey)
        val etGemini = view.findViewById<TextInputEditText>(R.id.etGeminiKey)

        etTwelve.setText(prefs.twelveDataKey)
        etGemini.setText(prefs.geminiKey)

        AlertDialog.Builder(this)
            .setView(view)
            .setPositiveButton("Simpan") { _, _ ->
                prefs.twelveDataKey = etTwelve.text?.toString().orEmpty()
                prefs.geminiKey = etGemini.text?.toString().orEmpty()
                Toast.makeText(this, "API Key tersimpan", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun runFullAnalysis() {
        val pair = binding.etPair.text?.toString()?.trim()?.uppercase().orEmpty()
        if (pair.isEmpty()) {
            Toast.makeText(this, "Masukkan pair forex (mis. EUR/USD)", Toast.LENGTH_SHORT).show()
            return
        }
        if (prefs.twelveDataKey.isEmpty() || prefs.geminiKey.isEmpty()) {
            showApiKeyDialog()
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        binding.btnRunAnalysis.isEnabled = false
        binding.chatContainer.removeAllViews()
        binding.tvStatus.text = "Mengambil data 10m, 1h, dan 4h dari Twelve Data..."

        lifecycleScope.launch {
            val r10m = apiService.fetchTimeSeries(pair, "10min", "Time Frame 10 Menit", prefs.twelveDataKey)
            val r1h = apiService.fetchTimeSeries(pair, "1h", "Time Frame 1 Jam", prefs.twelveDataKey)
            val r4h = apiService.fetchTimeSeries(pair, "4h", "Time Frame 4 Jam", prefs.twelveDataKey)

            data10m = r10m.getOrNull()
            data1h = r1h.getOrNull()
            data4h = r4h.getOrNull()

            updateTfCard(binding.tvTf10mData, binding.tvBadge10m, data10m, r10m.exceptionOrNull()?.message)
            updateTfCard(binding.tvTf1hData, binding.tvBadge1h, data1h, r1h.exceptionOrNull()?.message)
            updateTfCard(binding.tvTf4hData, binding.tvBadge4h, data4h, r4h.exceptionOrNull()?.message)

            if (data10m == null && data1h == null && data4h == null) {
                binding.tvStatus.text = "Gagal mengambil semua data Twelve Data. Periksa API key / kuota."
                binding.progressBar.visibility = View.GONE
                binding.btnRunAnalysis.isEnabled = true
                return@launch
            }

            val contextData = buildString {
                appendLine("Pair: $pair")
                data10m?.let { appendLine("A. ${it.toPromptBlock()}") }
                data1h?.let { appendLine("B. ${it.toPromptBlock()}") }
                data4h?.let { appendLine("C. ${it.toPromptBlock()}") }
            }

            // 4 Chat Terstruktur ke Gemini
            val prompts = listOf(
                "Chat 1/4 • Struktur Tren Multi-Timeframe" to
                    "Kamu adalah analis forex profesional. Berdasarkan 3 data Twelve Data berikut, jelaskan arah tren utama di timeframe 10 menit, 1 jam, dan 4 jam secara ringkas.\n\n$contextData",
                "Chat 2/4 • Level Support & Resistance" to
                    "Dari data 3 timeframe ($pair) berikut, sebutkan area Support dan Resistance kunci serta kondisi momentum saat ini.\n\n$contextData",
                "Chat 3/4 • Skenario Entry, SL & TP" to
                    "Buatkan 1 skenario trading probabilitas terbaik (BUY / SELL / WAIT) untuk $pair berdasarkan keselarasan 10m, 1h, dan 4h lengkap dengan area Entry, Stop Loss, dan Take Profit.\n\n$contextData",
                "Chat 4/4 • Manajemen Risiko & Ringkasan" to
                    "Berikan kesimpulan akhir singkat dalam 3 poin (Bias Utama, Peringatan Risiko, Checklist Eksekusi) untuk $pair berdasarkan data:\n\n$contextData"
            )

            for ((title, prompt) in prompts) {
                binding.tvStatus.text = "Meminta analisa $title..."
                val aiRes = apiService.askGemini(prefs.geminiKey, prompt)
                val reply = aiRes.getOrElse { "Error: ${it.message}" }
                addChatBubble(title, reply)
            }

            binding.tvStatus.text = "Analisa 4 Chat selesai untuk $pair!"
            binding.progressBar.visibility = View.GONE
            binding.btnRunAnalysis.isEnabled = true
            renderSelectedChart()
        }
    }

    private fun sendCustomFollowUp() {
        val question = binding.etCustomChat.text?.toString()?.trim().orEmpty()
        if (question.isEmpty()) return
        if (prefs.geminiKey.isEmpty()) {
            showApiKeyDialog()
            return
        }

        val pair = binding.etPair.text?.toString()?.trim()?.uppercase().orEmpty()
        val dataSummary = buildString {
            appendLine("Pair aktif: $pair")
            data10m?.let { appendLine("10m: ${it.toSummaryText()}") }
            data1h?.let { appendLine("1h: ${it.toSummaryText()}") }
            data4h?.let { appendLine("4h: ${it.toSummaryText()}") }
        }

        binding.etCustomChat.setText("")
        binding.progressBar.visibility = View.VISIBLE

        lifecycleScope.launch {
            val prompt = """
                Pertanyaan lanjutan user tentang $pair:
                "$question"

                Data Twelve Data terakhir:
                $dataSummary

                Jawab singkat, jelas, dan langsung ke inti.
            """.trimIndent()

            val res = apiService.askGemini(prefs.geminiKey, prompt)
            addChatBubble("Tanya Lanjutan: $question", res.getOrElse { "Error: ${it.message}" })
            binding.progressBar.visibility = View.GONE
        }
    }

    private fun updateTfCard(tvData: TextView, tvBadge: TextView, data: TimeframeData?, errMsg: String?) {
        if (data != null) {
            tvData.text = data.toSummaryText()
            if (data.isBullish) {
                tvBadge.text = "BULLISH"
                tvBadge.setTextColor(ContextCompat.getColor(this, R.color.bullish_green))
            } else {
                tvBadge.text = "BEARISH"
                tvBadge.setTextColor(ContextCompat.getColor(this, R.color.bearish_red))
            }
        } else {
            tvData.text = "Gagal memuat data: ${errMsg ?: "Tidak diketahui"}"
            tvBadge.text = "ERROR"
            tvBadge.setTextColor(ContextCompat.getColor(this, R.color.warning_amber))
        }
    }

    private fun addChatBubble(title: String, body: String) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_card)
            setPadding(36, 28, 36, 28)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 20
            layoutParams = params
        }

        val tvTitle = TextView(this).apply {
            text = title
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.accent_cyan))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        }

        val tvBody = TextView(this).apply {
            text = body
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
            textSize = 13f
            setPadding(0, 12, 0, 0)
            setLineSpacing(4f, 1.15f)
        }

        card.addView(tvTitle)
        card.addView(tvBody)
        binding.chatContainer.addView(card)
    }

    private fun setupChartAppearance() {
        val chart = binding.candleChart
        chart.description.isEnabled = false
        chart.legend.textColor = Color.LTGRAY
        chart.setPinchZoom(true)
        chart.isDoubleTapToZoomEnabled = true
        chart.setNoDataText("Belum ada data chart. Tekan 'Muat Ulang Chart' atau 'Analisa'.")
        chart.setNoDataTextColor(Color.GRAY)

        chart.xAxis.apply {
            position = XAxis.XAxisPosition.BOTTOM
            textColor = Color.LTGRAY
            gridColor = Color.parseColor("#1E293B")
            setDrawLabels(false)
        }
        chart.axisLeft.apply {
            textColor = Color.LTGRAY
            gridColor = Color.parseColor("#1E293B")
        }
        chart.axisRight.isEnabled = false
    }

    private fun switchChartTf(tf: String) {
        currentChartTf = tf
        binding.btnChart10m.background = ContextCompat.getDrawable(
            this, if (tf == "10min") R.drawable.bg_chip_active else R.drawable.bg_chip_inactive
        )
        binding.btnChart1h.background = ContextCompat.getDrawable(
            this, if (tf == "1h") R.drawable.bg_chip_active else R.drawable.bg_chip_inactive
        )
        binding.btnChart4h.background = ContextCompat.getDrawable(
            this, if (tf == "4h") R.drawable.bg_chip_active else R.drawable.bg_chip_inactive
        )
        renderSelectedChart()
    }

    private fun fetchChartOnly() {
        val pair = binding.etPair.text?.toString()?.trim()?.uppercase().orEmpty()
        if (prefs.twelveDataKey.isEmpty()) {
            showApiKeyDialog()
            return
        }
        lifecycleScope.launch {
            Toast.makeText(this@MainActivity, "Memuat chart $pair ($currentChartTf)...", Toast.LENGTH_SHORT).show()
            val label = when (currentChartTf) {
                "10min" -> "Time Frame 10 Menit"
                "1h" -> "Time Frame 1 Jam"
                else -> "Time Frame 4 Jam"
            }
            val res = apiService.fetchTimeSeries(pair, currentChartTf, label, prefs.twelveDataKey)
            res.onSuccess { tfData ->
                when (currentChartTf) {
                    "10min" -> data10m = tfData
                    "1h" -> data1h = tfData
                    "4h" -> data4h = tfData
                }
                renderSelectedChart()
            }.onFailure {
                Toast.makeText(this@MainActivity, "Error: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun renderSelectedChart() {
        val pair = binding.etPair.text?.toString()?.trim()?.uppercase().orEmpty()
        binding.tvChartHeader.text = "Candlestick Chart • $pair ($currentChartTf)"

        val selected = when (currentChartTf) {
            "10min" -> data10m
            "1h" -> data1h
            else -> data4h
        } ?: return

        val entries = selected.candles.mapIndexed { idx, bar ->
            CandleEntry(idx.toFloat(), bar.high, bar.low, bar.open, bar.close)
        }

        val dataSet = CandleDataSet(entries, "$pair ($currentChartTf)").apply {
            shadowColor = Color.GRAY
            shadowWidth = 1f
            decreasingColor = Color.parseColor("#EF4444")
            decreasingPaintStyle = Paint.Style.FILL
            increasingColor = Color.parseColor("#10B981")
            increasingPaintStyle = Paint.Style.FILL
            neutralColor = Color.CYAN
            setDrawValues(false)
        }

        binding.candleChart.data = CandleData(dataSet)
        binding.candleChart.invalidate()
    }
}
