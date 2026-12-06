package com.pipex.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class JimmyChatMessage(
    val sender: String, // "USER" or "JIMMY"
    val text: String,
    val timestampEat: String
)

data class JimmyContextSnapshot(
    val instrument: MarketInstrument,
    val liveRate: Double?,
    val timeframe: PipexTimeframe,
    val scalperMode: Boolean,
    val activeIndicators: Set<String>,
    val tradePlan: TradePlanResult,
    val upcomingHighImpactEvents: List<LiveCalendarEvent>,
    val latestHeadlines: List<LiveNewsArticle>,
    val optionalApiKey: String
)

data class JimmyTurnOutcome(
    val replyText: String,
    val switchInstrument: MarketInstrument? = null,
    val switchTimeframe: PipexTimeframe? = null,
    val setScalperMode: Boolean? = null,
    val toggleIndicator: String? = null
)

object JimmyChatEngine {
    suspend fun respond(
        userMessage: String,
        history: List<JimmyChatMessage>,
        ctx: JimmyContextSnapshot
    ): JimmyTurnOutcome {
        val clean = userMessage.trim()
        val upper = clean.uppercase(Locale.US)

        // 1. Check direct app controls first
        if (upper.contains("SCALPER ON") || upper == "SCALPING ON") {
            return JimmyTurnOutcome(
                replyText = "Scalper mode is ON for ${ctx.instrument.symbol} (${ctx.timeframe.label}). Remember: scalping is just one lens—let me know if you want to compare this against higher-timeframe swing structure too.",
                setScalperMode = true
            )
        }
        if (upper.contains("SCALPER OFF") || upper == "SCALPING OFF") {
            return JimmyTurnOutcome(
                replyText = "Scalper mode is OFF. Back to broader intraday & swing structure analysis on ${ctx.instrument.symbol}.",
                setScalperMode = false
            )
        }

        // Indicator toggles via chat
        val indicatorMap = mapOf(
            "EMA" to "EMA",
            "RSI" to "RSI",
            "MACD" to "MACD",
            "BOLLINGER" to "BB",
            "BB" to "BB",
            "VWAP" to "VWAP"
        )
        for ((keyword, code) in indicatorMap) {
            if ((upper.contains("ADD $keyword") || upper.contains("SHOW $keyword") || upper.contains("TOGGLE $keyword") || upper == keyword)) {
                val turningOn = !ctx.activeIndicators.contains(code)
                return JimmyTurnOutcome(
                    replyText = "${if (turningOn) "Added" else "Removed"} $code on your live ${ctx.instrument.symbol} chart.",
                    toggleIndicator = code
                )
            }
        }

        // Symbol switching via chat
        for (inst in MarketCatalog.allInstruments) {
            val compact = inst.symbol.replace("/", "")
            if (Regex("\\b${Regex.escape(inst.symbol)}\\b").containsMatchIn(upper) ||
                Regex("\\b${Regex.escape(compact)}\\b").containsMatchIn(upper)
            ) {
                if (upper.startsWith("SWITCH") || upper.startsWith("OPEN") || upper.startsWith("LOAD") || upper == inst.symbol || upper == compact) {
                    return JimmyTurnOutcome(
                        replyText = "Loaded ${inst.symbol} (${inst.name}) on ${ctx.timeframe.label}. What are we looking at—structure, macro drivers, or sizing a trade plan?",
                        switchInstrument = inst
                    )
                }
            }
        }

        // Timeframe switching via chat
        for (tf in PipexTimeframe.entries) {
            if (upper == tf.label || upper == "SWITCH TO ${tf.label}" || upper == "GO TO ${tf.label}" || upper == "TF ${tf.label}") {
                return JimmyTurnOutcome(
                    replyText = "Switched chart to ${tf.label} (EAT). What pattern or level are you tracking on ${ctx.instrument.symbol}?",
                    switchTimeframe = tf
                )
            }
        }

        // 2. If user provided a free OpenAI-compatible / Groq API key in Settings, call live LLM with full Pipex context
        if (ctx.optionalApiKey.isNotBlank()) {
            val cloudReply = callExternalLlm(clean, history, ctx)
            if (cloudReply != null) {
                return JimmyTurnOutcome(replyText = cloudReply)
            }
        }

        // 3. Built-in multi-turn conversational market co-pilot (handles any trading question back-and-forth)
        return JimmyTurnOutcome(
            replyText = buildConversationalReply(clean, history, ctx)
        )
    }

    private fun buildConversationalReply(
        prompt: String,
        history: List<JimmyChatMessage>,
        ctx: JimmyContextSnapshot
    ): String {
        val q = prompt.lowercase(Locale.US)
        val sym = ctx.instrument.symbol
        val tf = ctx.timeframe.label
        val liveSpot = ctx.liveRate?.let { String.format(Locale.US, "%.4f", it) } ?: "chart live feed"
        val plan = ctx.tradePlan
        val lastJimmyMsg = history.lastOrNull { it.sender == "JIMMY" }?.text.orEmpty()

        return when {
            q.contains("hi") || q.contains("hello") || q.contains("hey") || q.contains("yoh") || q.contains("sup") -> {
                "Hey! I'm right here with you on $sym ($tf • EAT). Whether you want to break down higher-timeframe direction, SMC/ICT liquidity, upcoming macro news, or calculate exact risk and lot sizing, talk to me—what's on your mind?"
            }

            q.contains("news") || q.contains("calendar") || q.contains("cpi") || q.contains("nfp") || q.contains("fomc") || q.contains("event") -> {
                val topEvents = ctx.upcomingHighImpactEvents.take(3)
                val topNews = ctx.latestHeadlines.take(2)
                buildString {
                    append("Looking at the live EAT feed for $sym:\n")
                    if (topEvents.isNotEmpty()) {
                        append("• High-Impact Calendar: ")
                        append(topEvents.joinToString(" | ") { "${it.dateEat} ${it.timeEat} ${it.currency} ${it.title} (Fcst: ${it.forecast})" })
                        append("\n")
                    } else {
                        append("• No high-impact events loaded yet—tap Refresh on the Economic Calendar tab if needed.\n")
                    }
                    if (topNews.isNotEmpty()) {
                        append("• Latest Headline: \"${topNews.first().headline}\" (${topNews.first().publishedEat}).\n")
                    }
                    append("Want me to explain how these releases typically sweep liquidity on $sym around NY overlap (15:00–18:00 EAT)?")
                }
            }

            q.contains("smc") || q.contains("ict") || q.contains("fvg") || q.contains("bos") || q.contains("liquidity") || q.contains("order block") -> {
                "For $sym on $tf (EAT), map your top-down narrative before looking for entries:\n" +
                    "1. Mark Asian range highs/lows (03:00–10:00 EAT) as resting liquidity.\n" +
                    "2. Watch for a sweep of one side during London (10:00–13:00 EAT) or NY Open (15:30 EAT) followed by a clear Break of Structure (BOS) or CHoCH.\n" +
                    "3. Look for an unmitigated Fair Value Gap (FVG) or Order Block in discount (for buys) or premium (for sells).\n" +
                    "Which timeframe bias are you leaning toward right now—bullish or bearish?"
            }

            q.contains("swing") || q.contains("position") || q.contains("higher timeframe") || q.contains("htf") -> {
                "For swing or multi-day positioning on $sym, ignore M1–M15 noise and anchor on D1, H4, and H1 structure. " +
                    "Right now your setup shows 1:${String.format(Locale.US, "%.2f", plan.riskRewardRatio)} R:R risking $${String.format(Locale.US, "%.2f", plan.riskAmountUsd)} (${String.format(Locale.US, "%.2f", plan.suggestedLots)} lots). " +
                    "On swing trades, widening your stop beyond H4 swing structure and reducing lot size keeps you safe through daily EAT session spikes. Are you targeting a weekly high/low?"
            }

            q.contains("lot") || q.contains("risk") || q.contains("rr") || q.contains("r:r") || q.contains("setup") || q.contains("entry") || q.contains("stop") -> {
                "Here is the exact math on your current $sym ($tf) plan:\n" +
                    "• Reference Rate: $liveSpot\n" +
                    "• Risk: $${String.format(Locale.US, "%.2f", plan.riskAmountUsd)} | Suggested Size: ${String.format(Locale.US, "%.2f", plan.suggestedLots)} lots\n" +
                    "• Reward-to-Risk: 1:${String.format(Locale.US, "%.2f", plan.riskRewardRatio)} (~$${String.format(Locale.US, "%.2f", plan.projectedProfitUsd)} potential)\n" +
                    "• Setup Quality Score: ${plan.confidenceScorePercent}%\n" +
                    "If you tell me your exact entry, stop loss, and reason for taking it, I'll critique the weak spots."
            }

            q.contains("why") || q.contains("explain") || q.contains("how") || q.contains("what do you think") -> {
                "Good follow-up. On $sym ($tf • ${EatTimeEngine.activeSessionLabel()}), price behavior depends on whether we are expanding out of a session range or consolidating ahead of US data. " +
                    (if (lastJimmyMsg.isNotBlank()) "Building on what we just discussed, " else "") +
                    "check if your Entry sits at a clean structural level rather than chasing mid-range candles. What timeframe are you taking your confirmation on?"
            }

            else -> {
                "Got it — looking at $sym ($tf • EAT, ref: $liveSpot): \"$prompt\". " +
                    "Right now your risk calculator is set for 1:${String.format(Locale.US, "%.2f", plan.riskRewardRatio)} R:R at ${String.format(Locale.US, "%.2f", plan.suggestedLots)} lots. " +
                    "Tell me whether you want to examine macro catalysts, higher-timeframe structure, indicator confluence (${ctx.activeIndicators.joinToString(", ").ifEmpty { "none active" }}), or refine your SL/TP levels."
            }
        }
    }

    private suspend fun callExternalLlm(
        prompt: String,
        history: List<JimmyChatMessage>,
        ctx: JimmyContextSnapshot
    ): String? = withContext(Dispatchers.IO) {
        try {
            val isGroq = ctx.optionalApiKey.startsWith("gsk_")
            val endpoint = if (isGroq) {
                "https://api.groq.com/openai/v1/chat/completions"
            } else {
                "https://api.openai.com/v1/chat/completions"
            }
            val model = if (isGroq) "llama-3.3-70b-versatile" else "gpt-4o-mini"

            val messages = JSONArray()
            messages.put(
                JSONObject().apply {
                    put("role", "system")
                    put(
                        "content",
                        "You are Jimmy, the conversational market analysis co-pilot inside the Pipex Android terminal. " +
                            "Current symbol: ${ctx.instrument.symbol} (${ctx.instrument.name}), Timeframe: ${ctx.timeframe.label}, " +
                            "Clock: ${EatTimeEngine.formattedEatClock()} (${EatTimeEngine.activeSessionLabel()}), " +
                            "Current setup R:R 1:${String.format(Locale.US, "%.2f", ctx.tradePlan.riskRewardRatio)}, " +
                            "Suggested lots: ${ctx.tradePlan.suggestedLots}. " +
                            "Discuss any trading style (swing, intraday, macro, SMC/ICT, psychology, or scalping). Never execute trades."
                    )
                }
            )
            history.takeLast(10).forEach { msg ->
                messages.put(
                    JSONObject().apply {
                        put("role", if (msg.sender == "USER") "user" else "assistant")
                        put("content", msg.text)
                    }
                )
            }
            messages.put(JSONObject().apply {
                put("role", "user")
                put("content", prompt)
            })

            val payload = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("temperature", 0.5)
            }

            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 12000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer ${ctx.optionalApiKey.trim()}")
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray()) }

            if (conn.responseCode == 200) {
                val resp = conn.inputStream.bufferedReader().use { it.readText() }
                val content = JSONObject(resp)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
                conn.disconnect()
                content
            } else {
                conn.disconnect()
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
