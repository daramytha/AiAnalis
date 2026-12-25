package com.forexai.analyzer.models

data class CandleBar(
    val datetime: String,
    val open: Float,
    val high: Float,
    val low: Float,
    val close: Float
)

data class TimeframeData(
    val label: String,
    val interval: String,
    val candles: List<CandleBar>,
    val latestClose: Float,
    val changePercent: Float,
    val highMax: Float,
    val lowMin: Float
) {
    val isBullish: Boolean get() = changePercent >= 0f

    fun toSummaryText(): String {
        val dir = if (isBullish) "NAIK (Bullish)" else "TURUN (Bearish)"
        return """
            Close: %.5f | Perubahan: %+.3f%% (%s)
            High: %.5f | Low: %.5f | Total Candle: %d
        """.trimIndent().format(
            latestClose, changePercent, dir, highMax, lowMin, candles.size
        )
    }

    fun toPromptBlock(): String {
        val recent = candles.takeLast(8).joinToString("; ") {
            "[${it.datetime}] O:${it.open} H:${it.high} L:${it.low} C:${it.close}"
        }
        return "$label ($interval) -> Close=$latestClose, Change=${"%.3f".format(changePercent)}%, High=$highMax, Low=$lowMin | 8 Candle Terakhir: $recent"
    }
}

data class ChatStep(
    val title: String,
    val promptSent: String,
    val aiReply: String
)
