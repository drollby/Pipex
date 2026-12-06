package com.pipex.app

import kotlin.math.abs
import kotlin.math.roundToInt

data class TradePlanInput(
    val symbol: String,
    val timeframe: PipexTimeframe,
    val direction: String, // "BUY" or "SELL"
    val accountBalanceUsd: Double,
    val riskPercent: Double,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val takeProfitPrice: Double,
    val pipOrPointValuePerLotUsd: Double,
    val priceStepPerUnit: Double
)

data class TradePlanResult(
    val riskAmountUsd: Double,
    val stopDistanceUnits: Double,
    val rewardDistanceUnits: Double,
    val riskRewardRatio: Double,
    val suggestedLots: Double,
    val projectedProfitUsd: Double,
    val confidenceScorePercent: Int,
    val jimmySummary: String
)

object JimmyRiskEngine {
    fun evaluate(input: TradePlanInput): TradePlanResult {
        val riskAmount = (input.accountBalanceUsd * (input.riskPercent / 100.0)).coerceAtLeast(0.0)
        val stopDist = abs(input.entryPrice - input.stopLossPrice)
        val rewardDist = abs(input.takeProfitPrice - input.entryPrice)

        val rrRatio = if (stopDist > 0.0) rewardDist / stopDist else 0.0
        val stopSteps = if (input.priceStepPerUnit > 0.0) stopDist / input.priceStepPerUnit else 0.0
        val rawLots = if (stopSteps > 0.0 && input.pipOrPointValuePerLotUsd > 0.0) {
            riskAmount / (stopSteps * input.pipOrPointValuePerLotUsd)
        } else {
            0.0
        }
        val roundedLots = ((rawLots * 100.0).roundToInt() / 100.0).coerceAtLeast(0.01)
        val projectedProfit = riskAmount * rrRatio

        val confidence = when {
            rrRatio >= 3.0 && input.riskPercent <= 2.0 -> 82
            rrRatio >= 2.0 && input.riskPercent <= 2.5 -> 74
            rrRatio >= 1.5 -> 63
            else -> 48
        }

        val summary = buildString {
            append("Jimmy (${input.symbol} • ${input.timeframe.label} • EAT): ")
            append("${input.direction} plan gives 1:${String.format("%.2f", rrRatio)} R:R, ")
            append("risking $${String.format("%.2f", riskAmount)} at ${String.format("%.2f", roundedLots)} lots ")
            append("for ~$${String.format("%.2f", projectedProfit)} target profit. Read-only analysis only.")
        }

        return TradePlanResult(
            riskAmountUsd = riskAmount,
            stopDistanceUnits = stopDist,
            rewardDistanceUnits = rewardDist,
            riskRewardRatio = rrRatio,
            suggestedLots = roundedLots,
            projectedProfitUsd = projectedProfit,
            confidenceScorePercent = confidence,
            jimmySummary = summary
        )
    }
}
