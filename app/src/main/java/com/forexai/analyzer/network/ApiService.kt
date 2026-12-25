package com.forexai.analyzer.network

import com.forexai.analyzer.models.CandleBar
import com.forexai.analyzer.models.TimeframeData
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchTimeSeries(
        symbol: String,
        interval: String,
        label: String,
        apiKey: String,
        outputSize: Int = 36
    ): Result<TimeframeData> = withContext(Dispatchers.IO) {
        try {
            val encodedSymbol = URLEncoder.encode(symbol.trim().uppercase(), "UTF-8")
            val url = "https://api.twelvedata.com/time_series?symbol=$encodedSymbol&interval=$interval&outputsize=$outputSize&apikey=$apiKey"
            val request = Request.Builder().url(url).get().build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("HTTP ${response.code}: Gagal mengambil data $interval"))
                }

                val root = gson.fromJson(body, JsonObject::class.java)
                if (root.has("status") && root.get("status").asString == "error") {
                    val msg = root.get("message")?.asString ?: "Error dari Twelve Data"
                    return@withContext Result.failure(Exception(msg))
                }

                val values = root.getAsJsonArray("values")
                    ?: return@withContext Result.failure(Exception("Data candle kosong untuk $symbol ($interval)"))

                val parsed = mutableListOf<CandleBar>()
                for (i in values.size() - 1 downTo 0) {
                    val item = values[i].asJsonObject
                    parsed.add(
                        CandleBar(
                            datetime = item.get("datetime").asString,
                            open = item.get("open").asString.toFloat(),
                            high = item.get("high").asString.toFloat(),
                            low = item.get("low").asString.toFloat(),
                            close = item.get("close").asString.toFloat()
                        )
                    )
                }

                val firstOpen = parsed.first().open
                val lastClose = parsed.last().close
                val changePct = if (firstOpen != 0f) ((lastClose - firstOpen) / firstOpen) * 100f else 0f
                val highMax = parsed.maxOf { it.high }
                val lowMin = parsed.minOf { it.low }

                Result.success(
                    TimeframeData(
                        label = label,
                        interval = interval,
                        candles = parsed,
                        latestClose = lastClose,
                        changePercent = changePct,
                        highMax = highMax,
                        lowMin = lowMin
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun askGemini(
        apiKey: String,
        prompt: String,
        model: String = "gemini-3.5-flash-lite"
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

            val payload = JsonObject().apply {
                val contents = JsonArray().apply {
                    add(JsonObject().apply {
                        val parts = JsonArray().apply {
                            add(JsonObject().apply {
                                addProperty("text", prompt)
                            })
                        }
                        add("parts", parts)
                    })
                }
                add("contents", contents)
            }

            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception("Gemini HTTP ${response.code}: $body"))
                }

                val root = gson.fromJson(body, JsonObject::class.java)
                val text = root
                    .getAsJsonArray("candidates")
                    ?.get(0)?.asJsonObject
                    ?.getAsJsonObject("content")
                    ?.getAsJsonArray("parts")
                    ?.get(0)?.asJsonObject
                    ?.get("text")?.asString
                    ?: "Tidak ada respon teks dari Gemini."

                Result.success(text.trim())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
