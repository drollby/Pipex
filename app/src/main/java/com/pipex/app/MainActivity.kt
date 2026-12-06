package com.pipex.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0D1117)
                ) {
                    PipexTerminalScreen()
                }
            }
        }
    }
}

@Composable
fun PipexTerminalScreen() {
    var eatClock by remember { mutableStateOf(EatTimeEngine.formattedEatClock()) }
    var activeSession by remember { mutableStateOf(EatTimeEngine.activeSessionLabel()) }

    LaunchedEffect(Unit) {
        while (true) {
            eatClock = EatTimeEngine.formattedEatClock()
            activeSession = EatTimeEngine.activeSessionLabel()
            delay(1000L)
        }
    }

    var selectedSymbol by remember { mutableStateOf("XAU/USD") }
    var selectedTimeframe by remember { mutableStateOf(PipexTimeframe.M15) }
    var scalperMode by remember { mutableStateOf(false) }

    var jimmyInput by remember { mutableStateOf("") }
    var jimmyResponse by remember {
        mutableStateOf("Jimmy online (EAT). Type 'M5', 'NAS100', or 'scalper on' and tap Ask Jimmy.")
    }

    var balanceText by remember { mutableStateOf("1000") }
    var riskPctText by remember { mutableStateOf("1.5") }
    var entryText by remember { mutableStateOf("2650.00") }
    var slText by remember { mutableStateOf("2640.00") }
    var tpText by remember { mutableStateOf("2675.00") }

    val balance = balanceText.toDoubleOrNull() ?: 1000.0
    val riskPct = riskPctText.toDoubleOrNull() ?: 1.5
    val entry = entryText.toDoubleOrNull() ?: 2650.0
    val sl = slText.toDoubleOrNull() ?: 2640.0
    val tp = tpText.toDoubleOrNull() ?: 2675.0

    val stepPerUnit = if (selectedSymbol == "EUR/USD") 0.0001 else 1.0
    val pipValuePerLot = if (selectedSymbol == "EUR/USD") 10.0 else 1.0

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "PIPEX TERMINAL",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF58A6FF)
        )
        Text(
            text = "$eatClock • $activeSession",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF8B949E)
        )

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("XAU/USD", "EUR/USD", "NAS100", "US500").forEach { symbol ->
                FilterChip(
                    selected = selectedSymbol == symbol,
                    onClick = { selectedSymbol = symbol },
                    label = { Text(symbol) }
                )
            }
            FilterChip(
                selected = scalperMode,
                onClick = { scalperMode = !scalperMode },
                label = { Text(if (scalperMode) "Scalper: ON" else "Scalper: OFF") }
            )
        }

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

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Jimmy Co-Pilot (${selectedSymbol} • ${selectedTimeframe.label})",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE6EDF3)
                )
                OutlinedTextField(
                    value = jimmyInput,
                    onValueChange = { jimmyInput = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Instruction or market question") }
                )
                Button(
                    onClick = {
                        when (val action = JimmyCommandParser.parse(jimmyInput)) {
                            is JimmyAction.SwitchTimeframe -> {
                                selectedTimeframe = action.timeframe
                                jimmyResponse = "Jimmy switched timeframe to ${action.timeframe.label} (EAT)."
                            }
                            is JimmyAction.SwitchSymbol -> {
                                selectedSymbol = action.symbol
                                jimmyResponse = "Jimmy switched active pair to ${action.symbol}."
                            }
                            is JimmyAction.ToggleScalperMode -> {
                                scalperMode = action.enabled
                                jimmyResponse = "Jimmy set Scalper Mode to ${if (action.enabled) "ON" else "OFF"}."
                            }
                            is JimmyAction.ChatReply -> {
                                jimmyResponse = action.message
                            }
                        }
                        jimmyInput = ""
                    }
                ) {
                    Text("Ask Jimmy")
                }
                Text(
                    text = jimmyResponse,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFA5D6FF)
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161B22))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Risk & R:R Setup Evaluator (Read-Only)",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE6EDF3)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Balance (\$)") }
                    )
                    OutlinedTextField(
                        value = riskPctText,
                        onValueChange = { riskPctText = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Risk (%)") }
                    )
                }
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
                    text = "R:R 1:${String.format(Locale.US, "%.2f", planResult.riskRewardRatio)} • Lots: ${String.format(Locale.US, "%.2f", planResult.suggestedLots)} • Confidence: ${planResult.confidenceScorePercent}%",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7EE787)
                )
                Text(
                    text = planResult.jimmySummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFC9D1D9)
                )
            }
        }
    }
}
