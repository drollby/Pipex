package com.pipex.app

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class PipexWorkspaceTab(val label: String) {
    CHART("Live Chart & Setup"),
    MARKETS("All Markets"),
    CALENDAR("Economic Calendar"),
    NEWS("News & Reports")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0D1117)
                ) {
                    PipexLiveTerminalApp()
                }
            }
        }
    }
}

@Composable
fun PipexLiveTerminalApp() {
    val scope = rememberCoroutineScope()

    var eatClock by remember { mutableStateOf(EatTimeEngine.formattedEatClock()) }
    var activeSession by remember { mutableStateOf(EatTimeEngine.activeSessionLabel()) }

    LaunchedEffect(Unit) {
        while (true) {
            eatClock = EatTimeEngine.formattedEatClock()
            activeSession = EatTimeEngine.activeSessionLabel()
            delay(1000L)
        }
    }

    var selectedTab by remember { mutableStateOf(PipexWorkspaceTab.CHART) }
    var showJimmyDrawer by remember { mutableStateOf(false) }
    var showSettingsDrawer by remember { mutableStateOf(false) }

    var selectedInstrument by remember { mutableStateOf(MarketCatalog.findBySymbol("XAU/USD")) }
    var selectedCategory by remember { mutableStateOf(MarketCategory.ALL) }
    var marketSearch by remember { mutableStateOf("") }
    var selectedTimeframe by remember { mutableStateOf(PipexTimeframe.M15) }
    var scalperMode by remember { mutableStateOf(false) }
    var activeIndicators by remember { mutableStateOf(setOf("EMA", "RSI")) }

    var liveRates by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var ratesStatus by remember { mutableStateOf("Syncing live rates...") }

    var calendarEvents by remember { mutableStateOf<List<LiveCalendarEvent>>(emptyList()) }
    var calendarStatus by remember { mutableStateOf("Loading live EAT calendar...") }
    var impactFilter by remember { mutableStateOf("ALL") }

    var newsArticles by remember { mutableStateOf<List<LiveNewsArticle>>(emptyList()) }
    var newsStatus by remember { mutableStateOf("Loading live market desk...") }

    var balanceText by remember { mutableStateOf("1000") }
    var riskPctText by remember { mutableStateOf("1.5") }
    var entryText by remember { mutableStateOf(selectedInstrument.defaultEntry.toString()) }
    var slText by remember { mutableStateOf(selectedInstrument.defaultSl.toString()) }
    var tpText by remember { mutableStateOf(selectedInstrument.defaultTp.toString()) }
    var optionalApiKey by remember { mutableStateOf("") }

    var jimmyDraft by remember { mutableStateOf("") }
    var jimmySending by remember { mutableStateOf(false) }
    var chatHistory by remember {
        mutableStateOf(
            listOf(
                JimmyChatMessage(
                    sender = "JIMMY",
                    text = "Jimmy online (EAT). Ask me anything—market structure, macro news, swing or intraday setups, indicators, or lot-size math. Tap 'Hide' anytime to tuck me away.",
                    timestampEat = EatTimeEngine.formattedEatClock()
                )
            )
        )
    }

    fun selectInstrument(inst: MarketInstrument) {
        selectedInstrument = inst
        val spot = liveRates[inst.symbol]
        if (spot != null && spot > 0.0) {
            val step = inst.priceStepPerUnit * 20.0
            entryText = String.format(Locale.US, if (spot < 10.0) "%.4f" else "%.2f", spot)
            slText = String.format(Locale.US, if (spot < 10.0) "%.4f" else "%.2f", spot - step)
            tpText = String.format(Locale.US, if (spot < 10.0) "%.4f" else "%.2f", spot + step * 2.5)
        } else {
            entryText = inst.defaultEntry.toString()
            slText = inst.defaultSl.toString()
            tpText = inst.defaultTp.toString()
        }
    }

    fun refreshAllInternetFeeds() {
        scope.launch {
            ratesStatus = "Refreshing live rates..."
            val fetchedRates = MarketCatalog.fetchLiveReferencePrices()
            if (fetchedRates.isNotEmpty()) {
                liveRates = fetchedRates
                ratesStatus = "Live rates updated (${fetchedRates.size} feeds • EAT)"
            } else {
                ratesStatus = "Chart live stream active (FX reference endpoint offline)"
            }
        }
        scope.launch {
            calendarStatus = "Fetching live weekly calendar..."
            val (events, status) = MacroFeedEngine.fetchLiveEconomicCalendar()
            calendarEvents = events
            calendarStatus = status
        }
        scope.launch {
            newsStatus = "Fetching live market news..."
            val (articles, status) = MacroFeedEngine.fetchLiveMarketNews()
            newsArticles = articles
            newsStatus = status
        }
    }

    LaunchedEffect(Unit) {
        refreshAllInternetFeeds()
    }

    val balance = balanceText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1000.0
    val riskPct = riskPctText.toDoubleOrNull()?.coerceIn(0.1, 25.0) ?: 1.5
    val entry = entryText.toDoubleOrNull() ?: selectedInstrument.defaultEntry
    val sl = slText.toDoubleOrNull() ?: selectedInstrument.defaultSl
    val tp = tpText.toDoubleOrNull() ?: selectedInstrument.defaultTp

    val tradePlan = remember(selectedInstrument, selectedTimeframe, balance, riskPct, entry, sl, tp) {
        JimmyRiskEngine.evaluate(
            TradePlanInput(
                symbol = selectedInstrument.symbol,
                timeframe = selectedTimeframe,
                direction = if (tp >= entry) "BUY" else "SELL",
                accountBalanceUsd = balance,
                riskPercent = riskPct,
                entryPrice = entry,
                stopLossPrice = sl,
                takeProfitPrice = tp,
                pipOrPointValuePerLotUsd = selectedInstrument.pipValuePerLotUsd,
                priceStepPerUnit = selectedInstrument.priceStepPerUnit
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PIPEX LIVE TERMINAL",
                    style = MaterialTheme.typography.titleLarge,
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
                    selected = showJimmyDrawer,
                    onClick = { showJimmyDrawer = !showJimmyDrawer },
                    label = { Text(if (showJimmyDrawer) "Jimmy: ON" else "Jimmy") }
                )
                FilterChip(
                    selected = showSettingsDrawer,
                    onClick = { showSettingsDrawer = !showSettingsDrawer },
                    label = { Text("Settings") }
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PipexWorkspaceTab.entries.forEach { tab ->
                FilterChip(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    label = { Text(tab.label) }
                )
            }
        }

        val spotRate = liveRates[selectedInstrument.symbol]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161B22), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${selectedInstrument.symbol} • ${selectedInstrument.name}",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFE6EDF3)
                )
                Text(
                    text = if (spotRate != null) {
                        "Live Spot Ref: ${String.format(Locale.US, if (spotRate < 10.0) "%.4f" else "%.2f", spotRate)}"
                    } else {
                        "Live Chart Stream (${selectedInstrument.tvSymbol})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF7EE787)
                )
            }
            OutlinedButton(onClick = { refreshAllInternetFeeds() }) {
                Text("Sync Live")
            }
        }

        if (showSettingsDrawer) {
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
                            text = "Pipex Settings & Data Connections",
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE6EDF3)
                        )
                        TextButton(onClick = { showSettingsDrawer = false }) { Text("Close") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = balanceText,
                            onValueChange = { balanceText = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Default Balance ($)") }
                        )
                        OutlinedTextField(
                            value = riskPctText,
                            onValueChange = { riskPctText = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Default Risk (%)") }
                        )
                    }
                    OutlinedTextField(
                        value = optionalApiKey,
                        onValueChange = { optionalApiKey = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Optional Free Groq/OpenAI Key for Jimmy AI") }
                    )
                    Text(
                        text = "Feed Status: $ratesStatus",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8B949E)
                    )
                    Text(
                        text = "Safety Policy: 100% Read-Only Analysis • Zero Automated Trade Execution • EAT (UTC+3)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF7EE787)
                    )
                }
            }
        }

        if (showJimmyDrawer) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFF58A6FF), RoundedCornerShape(12.dp))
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
                            text = "Jimmy Co-Pilot • ${selectedInstrument.symbol} (${selectedTimeframe.label})",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF58A6FF)
                        )
                        TextButton(onClick = { showJimmyDrawer = false }) { Text("Hide") }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 240.dp)
                            .verticalScroll(rememberScrollState())
                            .background(Color(0xFF0D1117), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chatHistory.forEach { msg ->
                            val isUser = msg.sender == "USER"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isUser) Color(0xFF1F6FEB).copy(alpha = 0.25f) else Color(0xFF161B22),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "${if (isUser) "You" else "Jimmy"} • ${msg.timestampEat}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isUser) Color(0xFF79C0FF) else Color(0xFF7EE787)
                                )
                                Text(msg.text, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE6EDF3))
                            }
                        }
                    }
                    OutlinedTextField(
                        value = jimmyDraft,
                        onValueChange = { jimmyDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Chat with Jimmy (structure, news, swing, R:R, or commands)...") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !jimmySending && jimmyDraft.isNotBlank(),
                            onClick = {
                                val userText = jimmyDraft.trim()
                                jimmyDraft = ""
                                val nowEat = EatTimeEngine.formattedEatClock()
                                val updatedHistory = chatHistory + JimmyChatMessage("USER", userText, nowEat)
                                chatHistory = updatedHistory
                                jimmySending = true
                                scope.launch {
                                    try {
                                        val outcome = JimmyChatEngine.respond(
                                            userMessage = userText,
                                            history = updatedHistory,
                                            ctx = JimmyContextSnapshot(
                                                instrument = selectedInstrument,
                                                liveRate = liveRates[selectedInstrument.symbol],
                                                timeframe = selectedTimeframe,
                                                scalperMode = scalperMode,
                                                activeIndicators = activeIndicators,
                                                tradePlan = tradePlan,
                                                upcomingHighImpactEvents = calendarEvents.filter {
                                                    it.impact.equals("High", ignoreCase = true)
                                                },
                                                latestHeadlines = newsArticles,
                                                optionalApiKey = optionalApiKey
                                            )
                                        )
                                        outcome.switchInstrument?.let { selectInstrument(it) }
                                        outcome.switchTimeframe?.let { selectedTimeframe = it }
                                        outcome.setScalperMode?.let { scalperMode = it }
                                        outcome.toggleIndicator?.let { code ->
                                            activeIndicators = if (activeIndicators.contains(code)) {
                                                activeIndicators - code
                                            } else {
                                                activeIndicators + code
                                            }
                                        }
                                        chatHistory = chatHistory + JimmyChatMessage(
                                            sender = "JIMMY",
                                            text = outcome.replyText,
                                            timestampEat = EatTimeEngine.formattedEatClock()
                                        )
                                    } finally {
                                        jimmySending = false
                                    }
                                }
                            }
                        ) {
                            Text(if (jimmySending) "Thinking..." else "Send")
                        }
                        OutlinedButton(
                            onClick = {
                                chatHistory = listOf(
                                    JimmyChatMessage(
                                        sender = "JIMMY",
                                        text = "Chat cleared. Ready on ${selectedInstrument.symbol} (${selectedTimeframe.label} • EAT)—what should we look at?",
                                        timestampEat = EatTimeEngine.formattedEatClock()
                                    )
                                )
                            }
                        ) { Text("Clear") }
                    }
                }
            }
        }

        when (selectedTab) {
            PipexWorkspaceTab.CHART -> {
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
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("EMA" to "EMA 20/50", "RSI" to "RSI (14)", "MACD" to "MACD", "BB" to "Bollinger", "VWAP" to "VWAP").forEach { (code, label) ->
                        FilterChip(
                            selected = activeIndicators.contains(code),
                            onClick = {
                                activeIndicators = if (activeIndicators.contains(code)) activeIndicators - code else activeIndicators + code
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = scalperMode,
                        onClick = { scalperMode = !scalperMode },
                        label = { Text(if (scalperMode) "Scalper: ON" else "Scalper: OFF") }
                    )
                }
                LiveTradingViewChartCard(
                    instrument = selectedInstrument,
                    timeframe = selectedTimeframe,
                    activeIndicators = activeIndicators
                )
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Position & R:R Evaluator • ${selectedInstrument.symbol} (${selectedTimeframe.label})",
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFE6EDF3)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = entryText,
                                onValueChange = { entryText = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Entry") }
                            )
                            OutlinedTextField(
                                value = slText,
                                onValueChange = { slText = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Stop Loss") }
                            )
                            OutlinedTextField(
                                value = tpText,
                                onValueChange = { tpText = it },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("Take Profit") }
                            )
                        }
                        Text(
                            text = "R:R 1:${String.format(Locale.US, "%.2f", tradePlan.riskRewardRatio)} • Suggested Lots: ${String.format(Locale.US, "%.2f", tradePlan.suggestedLots)} • Confidence: ${tradePlan.confidenceScorePercent}%",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7EE787)
                        )
                        Text(tradePlan.jimmySummary, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D1D9))
                    }
                }
            }

            PipexWorkspaceTab.MARKETS -> AllMarketsDirectoryCard(
                selectedInstrument = selectedInstrument,
                selectedCategory = selectedCategory,
                onCategoryChange = { selectedCategory = it },
                searchQuery = marketSearch,
                onSearchChange = { marketSearch = it },
                liveRates = liveRates,
                ratesStatus = ratesStatus,
                onSelectInstrument = { inst ->
                    selectInstrument(inst)
                    selectedTab = PipexWorkspaceTab.CHART
                }
            )

            PipexWorkspaceTab.CALENDAR -> LiveEconomicCalendarCard(
                events = calendarEvents,
                statusMessage = calendarStatus,
                impactFilter = impactFilter,
                onImpactFilterChange = { impactFilter = it },
                onRefresh = { refreshAllInternetFeeds() }
            )

            PipexWorkspaceTab.NEWS -> LiveNewsFeedCard(
                articles = newsArticles,
                statusMessage = newsStatus,
                onRefresh = { refreshAllInternetFeeds() }
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LiveTradingViewChartCard(
    instrument: MarketInstrument,
    timeframe: PipexTimeframe,
    activeIndicators: Set<String>
) {
    val tvInterval = remember(timeframe) {
        when (timeframe) {
            PipexTimeframe.M1 -> "1"
            PipexTimeframe.M2 -> "2"
            PipexTimeframe.M3 -> "3"
            PipexTimeframe.M4 -> "4"
            PipexTimeframe.M5 -> "5"
            PipexTimeframe.M10 -> "10"
            PipexTimeframe.M15 -> "15"
            PipexTimeframe.M30 -> "30"
            PipexTimeframe.H1 -> "60"
            PipexTimeframe.H2 -> "120"
            PipexTimeframe.H4 -> "240"
            PipexTimeframe.D1 -> "D"
            PipexTimeframe.W1 -> "W"
            PipexTimeframe.MN -> "M"
        }
    }
    val studiesJson = remember(activeIndicators) {
        val list = mutableListOf<String>()
        if (activeIndicators.contains("EMA")) list.add("\"STD;EMA\"")
        if (activeIndicators.contains("RSI")) list.add("\"STD;RSI\"")
        if (activeIndicators.contains("MACD")) list.add("\"STD;MACD\"")
        if (activeIndicators.contains("BB")) list.add("\"STD;Bollinger_Bands\"")
        if (activeIndicators.contains("VWAP")) list.add("\"STD;VWAP\"")
        "[${list.joinToString(",")}]"
    }
    val htmlPayload = remember(instrument.tvSymbol, tvInterval, studiesJson) {
        """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background-color: #0B0F14; overflow: hidden; }
            #tv_chart { width: 100%; height: 100%; }
          </style>
        </head>
        <body>
          <div id="tv_chart"></div>
          <script type="text/javascript" src="https://s3.tradingview.com/tv.js"></script>
          <script type="text/javascript">
            new TradingView.widget({
              "autosize": true,
              "symbol": "${instrument.tvSymbol}",
              "interval": "$tvInterval",
              "timezone": "Africa/Nairobi",
              "theme": "dark",
              "style": "1",
              "locale": "en",
              "toolbar_bg": "#0D1117",
              "enable_publishing": false,
              "allow_symbol_change": true,
              "hide_side_toolbar": false,
              "studies": $studiesJson,
              "container_id": "tv_chart"
            });
          </script>
        </body>
        </html>
        """.trimIndent()
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Live Market Chart • ${instrument.symbol} (${timeframe.label} • EAT / UTC+3)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF58A6FF)
            )
            AndroidView(
                modifier = Modifier.fillMaxWidth().height(340.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewClient = WebViewClient()
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        loadDataWithBaseURL("https://s3.tradingview.com", htmlPayload, "text/html", "UTF-8", null)
                    }
                },
                update = { webView ->
                    webView.loadDataWithBaseURL("https://s3.tradingview.com", htmlPayload, "text/html", "UTF-8", null)
                }
            )
        }
    }
}

@Composable
private fun AllMarketsDirectoryCard(
    selectedInstrument: MarketInstrument,
    selectedCategory: MarketCategory,
    onCategoryChange: (MarketCategory) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    liveRates: Map<String, Double>,
    ratesStatus: String,
    onSelectInstrument: (MarketInstrument) -> Unit
) {
    val filtered = remember(selectedCategory, searchQuery) {
        MarketCatalog.allInstruments.filter { inst ->
            val matchesCat = selectedCategory == MarketCategory.ALL || inst.category == selectedCategory
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() || inst.symbol.contains(q, ignoreCase = true) || inst.name.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("All Markets Watchlist (${filtered.size} Instruments)", fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
            Text(ratesStatus, style = MaterialTheme.typography.labelSmall, color = Color(0xFF7EE787))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search pair, metal, index, or crypto...") }
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MarketCategory.entries.forEach { cat ->
                    FilterChip(selected = selectedCategory == cat, onClick = { onCategoryChange(cat) }, label = { Text(cat.label) })
                }
            }
            filtered.forEach { inst ->
                val livePrice = liveRates[inst.symbol]
                val isSelected = inst.symbol == selectedInstrument.symbol
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isSelected) Color(0xFF1F6FEB).copy(alpha = 0.25f) else Color(0xFF0D1117), RoundedCornerShape(8.dp))
                        .clickable { onSelectInstrument(inst) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${inst.symbol} • ${inst.category.label}", fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
                        Text(inst.name, style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B949E))
                    }
                    Text(
                        text = if (livePrice != null) String.format(Locale.US, if (livePrice < 10.0) "%.4f" else "%.2f", livePrice) else "Open Chart",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF58A6FF)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveEconomicCalendarCard(
    events: List<LiveCalendarEvent>,
    statusMessage: String,
    impactFilter: String,
    onImpactFilterChange: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val visibleEvents = remember(events, impactFilter) {
        when (impactFilter) {
            "HIGH" -> events.filter { it.impact.equals("High", ignoreCase = true) }
            "MEDIUM" -> events.filter { it.impact.equals("High", ignoreCase = true) || it.impact.equals("Medium", ignoreCase = true) }
            else -> events
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live Economic Calendar (EAT)", fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
                OutlinedButton(onClick = onRefresh) { Text("Refresh") }
            }
            Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF58A6FF))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All Impact", "HIGH" to "High Only", "MEDIUM" to "High + Med").forEach { (key, label) ->
                    FilterChip(selected = impactFilter == key, onClick = { onImpactFilterChange(key) }, label = { Text(label) })
                }
            }
            if (visibleEvents.isEmpty()) {
                Text("No calendar releases match this filter right now. Tap Refresh to sync from the internet.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B949E))
            } else {
                visibleEvents.forEach { ev ->
                    val impactColor = when {
                        ev.impact.equals("High", ignoreCase = true) -> Color(0xFFF85149)
                        ev.impact.equals("Medium", ignoreCase = true) -> Color(0xFFD29922)
                        else -> Color(0xFF8B949E)
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF0D1117), RoundedCornerShape(8.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("${ev.dateEat} • ${ev.timeEat} • ${ev.currency} • ${ev.impact} Impact", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = impactColor)
                        Text(ev.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
                        Text("Forecast: ${ev.forecast}   |   Previous: ${ev.previous}", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B949E))
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveNewsFeedCard(
    articles: List<LiveNewsArticle>,
    statusMessage: String,
    onRefresh: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22)), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Live Market News & Reports (EAT)", fontWeight = FontWeight.Bold, color = Color(0xFFE6EDF3))
                OutlinedButton(onClick = onRefresh) { Text("Refresh") }
            }
            Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = Color(0xFF58A6FF))
            if (articles.isEmpty()) {
                Text("No news stories loaded yet. Ensure internet is connected and tap Refresh.", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8B949E))
            } else {
                articles.forEach { item ->
                    Column(
                        modifier = Modifier.fillMaxWidth().background(Color(0xFF0D1117), RoundedCornerShape(8.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("${item.source} • ${item.publishedEat}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF7EE787))
                        Text(item.headline, fontWeight = FontWeight.SemiBold, color = Color(0xFFE6EDF3))
                        Text(item.summary, style = MaterialTheme.typography.bodySmall, color = Color(0xFFC9D1D9))
                    }
                }
            }
        }
    }
}
