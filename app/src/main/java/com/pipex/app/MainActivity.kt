package com.pipex.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

private enum class PipexTab(val label: String) {
    CHART("Chart & Setup"),
    CALENDAR("Economic Calendar"),
    NEWS("News & Reports")
}

private data class CandleBar(
    val timeEat: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val tag: String? = null
)

private data class MacroEventItem(
    val timeEat: String,
    val currency: String,
    val title: String,
    val impact: String,
    val forecast: String
)

private data class NewsReportItem(
    val timeEat: String,
    val category: String,
    val headline: String,
    val summary: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0D1117)
                ) {
                    PipexFullTerminalScreen()
                }
            }
        }
    }
}

@Composable
fun PipexFullTerminalScreen() {
    var eatClock by remember { mutableStateOf(EatTimeEngine.formattedEatClock()) }
    var activeSession by remember { mutableStateOf(EatTimeEngine.activeSessionLabel()) }

    LaunchedEffect(Unit) {
        while (true) {
            eatClock = EatTimeEngine.formattedEatClock()
            activeSession = EatTimeEngine.activeSessionLabel()
            delay(1000L)
        }
    }

    var selectedTab by remember { mutableStateOf(PipexTab.CHART) }
    var selectedSymbol by remember { mutableStateOf("XAU/USD") }
    var selectedTimeframe by remember { mutableStateOf(PipexTimeframe.M15) }
    var scalperMode by remember { mutableStateOf(false) }

    // Toggleable panels: Jimmy is hidden by default until toggled on
    var showJimmyPanel by remember { mutableStateOf(false) }
    var showSettingsPanel by remember { mutableStateOf(false) }

    // SMC / ICT chart overlays
    var showSmcZones by remember { mutableStateOf(true) }
    var showLiquidityLevels by remember { mutableStateOf(true) }

    // Account & trade setup state with pair-aware defaults
    var balanceText by remember { mutableStateOf("1000") }
    var riskPctText by remember { mutableStateOf("1.5") }
    var entryText by remember { mutableStateOf("2650.00") }
    var slText by remember { mutableStateOf("2640.00") }
    var tpText by remember { mutableStateOf("2675.00") }

    fun applySymbolDefaults(symbol: String) {
        selectedSymbol = symbol
        when (symbol) {
            "EUR/USD" -> {
                entryText = "1.0850"
                slText = "1.0830"
                tpText = "1.0900"
            }
            "NAS100" -> {
                entryText = "20850.0"
                slText = "20790.0"
                tpText = "21000.0"
            }
            "US500" -> {
                entryText = "5980.0"
                slText = "5955.0"
                tpText = "6030.0"
            }
            else -> {
                entryText = "2650.00"
                slText = "2640.00"
                tpText = "2675.00"
            }
        }
    }

    var jimmyInput by remember { mutableStateOf("") }
    var jimmyReply by remember {
        mutableStateOf(
            "Jimmy ready (EAT). Ask for setup breakdown, switch pair/TF (e.g. 'EUR/USD', 'H1', 'scalper on'), or inspect SMC/ICT structure."
        )
    }

    val balance = balanceText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1000.0
    val riskPct = riskPctText.toDoubleOrNull()?.coerceIn(0.1, 25.0) ?: 1.5
    val entry = entryText.toDoubleOrNull() ?: 2650.0
    val sl = slText.toDoubleOrNull() ?: 2640.0
    val tp = tpText.toDoubleOrNull() ?: 2675.0

    val isFxPair = selectedSymbol == "EUR/USD"
    val stepPerUnit = if (isFxPair) 0.0001 else 1.0
    val pipValuePerLot = if (isFxPair) 10.0 else 1.0

    val planResult = remember(selectedSymbol, selectedTimeframe, balance, riskPct, entry, sl, tp) {
        JimmyRiskEngine.evaluate(
            TradePlanInput(
                symbol = selectedSymbol,
                timeframe = selectedTimeframe,
                direction = if (tp >= entry) "BUY" else "SELL",
                accountBalanceUsd = balance,
                riskPercent = riskPct,
                entryPrice = entry,
                stopLossPrice = sl,
                takeProfitPrice = tp,
                pipOrPointValuePerLotUsd = pipValuePerLot,
                priceStepPerUnit = stepPerUnit
            )
        )
    }

    val candles = remember(selectedSymbol, selectedTimeframe, entry, sl, tp) {
        buildSampleCandles(selectedSymbol, entry, sl, tp)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header + Jimmy & Settings Toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PIPEX TERMINAL",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF58A6FF)
                )
                Text(
                    text = "$eatClock • $activeSession",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8B949E)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = showJimmyPanel,
                    onClick = { showJimmyPanel = !showJimmyPanel },
                    label = { Text("Jimmy") }
                )
                FilterChip(
                    selected = showSettingsPanel,
                    onClick = { showSettingsPanel = !showSettingsPanel },
                    label = { Text("Settings") }
                )
            }
        }

        // Symbol & Scalper Bar
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("XAU/USD", "EUR/USD", "NAS100", "US500").forEach { symbol ->
                FilterChip(
                    selected = selectedSymbol == symbol,
                    onClick = { applySymbolDefaults(symbol) },
                    label = { Text(symbol) }
                )
            }
            FilterChip(
                selected = scalperMode,
                onClick = { scalperMode = !scalperMode },
                label = { Text(if (scalperMode) "Scalp: ON" else "Scalp: OFF") }
            )
        }

        // Full M1 - MN Timeframe Strip
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PipexTimeframe.entries.forEach { tf ->
                FilterChip(
                    selected = selectedTimeframe == tf,
                    onClick = { selectedTimeframe = tf },
                    label = { Text(tf.label) }
                )
            }
        }

        // Primary Workspace Tabs
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PipexTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.label) }
                )
            }
        }

        // Toggleable Settings Drawer
        if (showSettingsPanel) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Terminal Settings & Overlays",
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE6EDF3)
                        )
                        TextButton(onClick = { showSettingsPanel = false }) {
                            Text("Close")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = showSmcZones,
                            onClick = { showSmcZones = !showSmcZones },
                            label = { Text("SMC / FVG / BOS") }
                        )
                        FilterChip(
                            selected = showLiquidityLevels,
                            onClick = { showLiquidityLevels = !showLiquidityLevels },
                            label = { Text("Liquidity Levels") }
                        )
                    }
                    Text(
                        text = "Mode: Read-Only Analysis (Zero Auto-Execution) • Clock: EAT (UTC+3)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF7EE787)
                    )
                }
            }
        }

        // Toggleable Jimmy Co-Pilot Drawer (only visible when toggled ON)
        if (showJimmyPanel) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF30363D), RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Jimmy Co-Pilot • $selectedSymbol (${selectedTimeframe.label})",
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF58A6FF)
                        )
                        TextButton(onClick = { showJimmyPanel = false }) {
                            Text("Hide")
                        }
                    }
                    OutlinedTextField(
                        value = jimmyInput,
                        onValueChange = { jimmyInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Ask Jimmy or give an instruction...") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val prompt = jimmyInput.trim()
                                when (val parsed = JimmyCommandParser.parse(prompt)) {
                                    is JimmyAction.SwitchTimeframe -> {
                                        selectedTimeframe = parsed.timeframe
                                        jimmyReply = "Switched timeframe to ${parsed.timeframe.label} (EAT)."
                                    }
                                    is JimmyAction.SwitchSymbol -> {
                                        applySymbolDefaults(parsed.symbol)
                                        jimmyReply = "Switched pair to ${parsed.symbol} with sample levels loaded."
                                    }
                                    is JimmyAction.ToggleScalperMode -> {
                                        scalperMode = parsed.enabled
                                        jimmyReply = "Scalper mode set to ${if (parsed.enabled) "ON" else "OFF"}."
                                    }
                                    is JimmyAction.ChatReply -> {
                                        jimmyReply = buildJimmyMarketAnalysis(
                                            prompt = prompt,
                                            symbol = selectedSymbol,
                                            timeframe = selectedTimeframe,
                                            scalperMode = scalperMode,
                                            rrRatio = planResult.riskRewardRatio,
                                            suggestedLots = planResult.suggestedLots,
                                            riskUsd = planResult.riskAmountUsd
                                        )
                                    }
                                }
                                jimmyInput = ""
                            }
                        ) {
                            Text("Send to Jimmy")
                        }
                        OutlinedButton(
                            onClick = {
                                jimmyReply = buildJimmyMarketAnalysis(
                                    prompt = "Full setup review",
                                    symbol = selectedSymbol,
                                    timeframe = selectedTimeframe,
                                    scalperMode = scalperMode,
                                    rrRatio = planResult.riskRewardRatio,
                                    suggestedLots = planResult.suggestedLots,
                                    riskUsd = planResult.riskAmountUsd
                                )
                            }
                        ) {
                            Text("Analyze Setup")
                        }
                    }
                    Text(
                        text = jimmyReply,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE6EDF3)
                    )
                }
            }
        }

        // Tab Content
        when (selectedTab) {
            PipexTab.CHART -> {
                ChartAndStructureCard(
                    symbol = selectedSymbol,
                    timeframe = selectedTimeframe,
                    candles = candles,
                    entry = entry,
                    sl = sl,
                    tp = tp,
                    showSmcZones = showSmcZones,
                    showLiquidityLevels = showLiquidityLevels
                )

                SetupEvaluatorCard(
                    symbol = selectedSymbol,
                    timeframe = selectedTimeframe,
                    balanceText = balanceText,
                    onBalanceChange = { balanceText = it },
                    riskPctText = riskPctText,
                    onRiskPctChange = { riskPctText = it },
                    entryText = entryText,
                    onEntryChange = { entryText = it },
                    slText = slText,
                    onSlChange = { slText = it },
                    tpText = tpText,
                    onTpChange = { tpText = it },
                    rrRatio = planResult.riskRewardRatio,
                    suggestedLots = planResult.suggestedLots,
                    confidence = planResult.confidenceScorePercent,
                    summary = planResult.jimmySummary
                )
            }

            PipexTab.CALENDAR -> {
                EconomicCalendarCard(activeSession = activeSession)
            }

            PipexTab.NEWS -> {
                NewsAndReportsCard(symbol = selectedSymbol)
            }
        }
    }
}

@Composable
private fun ChartAndStructureCard(
    symbol: String,
    timeframe: PipexTimeframe,
    candles: List<CandleBar>,
    entry: Double,
    sl: Double,
    tp: Double,
    showSmcZones: Boolean,
    showLiquidityLevels: Boolean
) {
    val allPrices = candles.flatMap { listOf(it.high, it.low) } + listOf(entry, sl, tp)
    val rawMin = allPrices.minOrNull() ?: 0.0
    val rawMax = allPrices.maxOrNull() ?: 1.0
    val pad = max((rawMax - rawMin) * 0.12, 0.0005)
    val minPrice = rawMin - pad
    val maxPrice = rawMax + pad
    val span = max(maxPrice - minPrice, 0.0001)

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Structure Chart • $symbol (${timeframe.label} • EAT)",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE6EDF3)
            )
            Text(
                text = "Green = TP • Red = SL • Cyan = Entry" +
                    (if (showSmcZones) " • BOS/FVG active" else "") +
                    (if (showLiquidityLevels) " • EQH/EQL active" else ""),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF8B949E)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(Color(0xFF0B0F14), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                val w = size.width
                val h = size.height

                fun priceToY(p: Double): Float {
                    val ratio = ((p - minPrice) / span).toFloat().coerceIn(0f, 1f)
                    return h * (1f - ratio)
                }

                // Optional SMC / FVG zone band between candles 2 and 5
                if (showSmcZones && candles.size >= 6) {
                    val fvgTop = priceToY(max(candles[2].high, candles[4].low))
                    val fvgBottom = priceToY(min(candles[2].high, candles[4].low))
                    drawRect(
                        color = Color(0x33A371F7),
                        topLeft = Offset(w * 0.2f, min(fvgTop, fvgBottom)),
                        size = Size(w * 0.45f, max(absFloat(fvgBottom - fvgTop), 14f))
                    )
                }

                // Optional Liquidity sweep dashed reference line
                if (showLiquidityLevels) {
                    val liqY = priceToY(max(entry, tp))
                    drawLine(
                        color = Color(0xFFD29922),
                        start = Offset(0f, liqY),
                        end = Offset(w, liqY),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }

                // Draw horizontal TP, Entry, SL lines
                fun drawLevelLine(price: Double, color: Color) {
                    val y = priceToY(price)
                    drawLine(
                        color = color,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 2.5f
                    )
                }
                drawLevelLine(tp, Color(0xFF3FB950))
                drawLevelLine(entry, Color(0xFF58A6FF))
                drawLevelLine(sl, Color(0xFFF85149))

                // Draw candles
                val count = max(candles.size, 1)
                val slotWidth = w / count
                val bodyWidth = max(slotWidth * 0.52f, 6f)

                candles.forEachIndexed { idx, c ->
                    val centerX = idx * slotWidth + slotWidth / 2f
                    val highY = priceToY(c.high)
                    val lowY = priceToY(c.low)
                    val openY = priceToY(c.open)
                    val closeY = priceToY(c.close)
                    val bullish = c.close >= c.open
                    val candleColor = if (bullish) Color(0xFF3FB950) else Color(0xFFF85149)

                    // Wick
                    drawLine(
                        color = candleColor,
                        start = Offset(centerX, highY),
                        end = Offset(centerX, lowY),
                        strokeWidth = 2f
                    )

                    // Body
                    val topY = min(openY, closeY)
                    val bodyH = max(absFloat(closeY - openY), 4f)
                    drawRect(
                        color = candleColor,
                        topLeft = Offset(centerX - bodyWidth / 2f, topY),
                        size = Size(bodyWidth, bodyH)
                    )
                }
            }
        }
    }
}

private fun absFloat(v: Float): Float = if (v < 0f) -v else v

@Composable
private fun SetupEvaluatorCard(
    symbol: String,
    timeframe: PipexTimeframe,
    balanceText: String,
    onBalanceChange: (String) -> Unit,
    riskPctText: String,
    onRiskPctChange: (String) -> Unit,
    entryText: String,
    onEntryChange: (String) -> Unit,
    slText: String,
    onSlChange: (String) -> Unit,
    tpText: String,
    onTpChange: (String) -> Unit,
    rrRatio: Double,
    suggestedLots: Double,
    confidence: Int,
    summary: String
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Risk & R:R Evaluator • $symbol (${timeframe.label})",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE6EDF3)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = balanceText,
                    onValueChange = onBalanceChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Balance ($)") }
                )
                OutlinedTextField(
                    value = riskPctText,
                    onValueChange = onRiskPctChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Risk (%)") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = entryText,
                    onValueChange = onEntryChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Entry") }
                )
                OutlinedTextField(
                    value = slText,
                    onValueChange = onSlChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("SL") }
                )
                OutlinedTextField(
                    value = tpText,
                    onValueChange = onTpChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("TP") }
                )
            }
            Text(
                text = "R:R 1:${String.format(Locale.US, "%.2f", rrRatio)} • Lots: ${String.format(Locale.US, "%.2f", suggestedLots)} • Confidence: $confidence%",
                fontWeight = FontWeight.Bold,
                color = Color(0xFF7EE787)
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFC9D1D9)
            )
        }
    }
}

@Composable
private fun EconomicCalendarCard(activeSession: String) {
    val events = remember {
        listOf(
            MacroEventItem("16:30 EAT", "USD", "US CPI / Core Inflation Release", "High", "Forecast 2.7%"),
            MacroEventItem("17:45 EAT", "USD", "Flash Services & Composite PMI", "Medium", "Forecast 52.4"),
            MacroEventItem("22:00 EAT", "USD", "FOMC / Fed Policy Commentary", "High", "Watch Volatility")
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Economic Calendar (Locked to EAT / UTC+3)",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE6EDF3)
            )
            Text(
                text = "Current Session Window: $activeSession",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF58A6FF)
            )
            events.forEach { ev ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D1117), RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "${ev.timeEat} • ${ev.currency} • Impact: ${ev.impact}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (ev.impact == "High") Color(0xFFF85149) else Color(0xFFD29922)
                    )
                    Text(
                        text = ev.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFE6EDF3)
                    )
                    Text(
                        text = ev.forecast,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B949E)
                    )
                }
            }
        }
    }
}

@Composable
private fun NewsAndReportsCard(symbol: String) {
    val items = remember(symbol) {
        listOf(
            NewsReportItem(
                timeEat = "10:00 EAT",
                category = "Session Brief",
                headline = "$symbol London & NY Liquidity Watch",
                summary = "Track prior session highs/lows and fair value gaps around session open transitions in EAT before sizing risk."
            ),
            NewsReportItem(
                timeEat = "15:30 EAT",
                category = "Macro Desk",
                headline = "US Rates, Yields & Dollar Index Context",
                summary = "Monitor US treasury yield reactions and liquidity sweeps around major East Africa Time release windows."
            ),
            NewsReportItem(
                timeEat = "Read-Only",
                category = "Risk Notice",
                headline = "Manual Execution Only — Zero Auto-Trading",
                summary = "Pipex provides structure overlays, macro schedules, and risk math for your own analysis."
            )
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "News & Market Reports ($symbol • EAT)",
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFE6EDF3)
            )
            items.forEach { news ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D1117), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${news.timeEat} • ${news.category}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF58A6FF)
                    )
                    Text(
                        text = news.headline,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE6EDF3)
                    )
                    Text(
                        text = news.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFC9D1D9)
                    )
                }
            }
        }
    }
}

private fun buildSampleCandles(
    symbol: String,
    entry: Double,
    sl: Double,
    tp: Double
): List<CandleBar> {
    val unit = if (symbol == "EUR/USD") 0.0005 else max(kotlin.math.abs(entry - sl) * 0.15, 1.0)
    val base = min(entry, sl)
    return listOf(
        CandleBar("10:00", base, base + unit * 2.2, base - unit * 0.5, base + unit * 1.6),
        CandleBar("11:00", base + unit * 1.6, base + unit * 3.0, base + unit * 1.1, base + unit * 2.6),
        CandleBar("12:00", base + unit * 2.6, base + unit * 3.8, base + unit * 2.0, base + unit * 3.4),
        CandleBar("13:00", base + unit * 3.4, base + unit * 3.6, base + unit * 1.8, base + unit * 2.2),
        CandleBar("14:00", base + unit * 2.2, base + unit * 4.2, base + unit * 2.1, base + unit * 3.9),
        CandleBar("15:00", base + unit * 3.9, max(tp, base + unit * 5.0), base + unit * 3.2, entry)
    )
}

private fun buildJimmyMarketAnalysis(
    prompt: String,
    symbol: String,
    timeframe: PipexTimeframe,
    scalperMode: Boolean,
    rrRatio: Double,
    suggestedLots: Double,
    riskUsd: Double
): String {
    val modeLabel = if (scalperMode) "Scalper mode is active (tighter structure & session focus)" else "Standard intraday/swing analysis"
    val questionNote = if (prompt.isNotBlank()) " Regarding '$prompt':" else ""
    return "Jimmy ($symbol • ${timeframe.label} • EAT):$questionNote $modeLabel. Current setup shows 1:${String.format(Locale.US, "%.2f", rrRatio)} R:R with $${String.format(Locale.US, "%.2f", riskUsd)} risk (~${String.format(Locale.US, "%.2f", suggestedLots)} lots). Confirm BOS/FVG alignment and EAT session volatility before acting manually."
}
