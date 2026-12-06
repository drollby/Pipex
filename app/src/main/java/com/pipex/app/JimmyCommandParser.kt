package com.pipex.app

sealed class JimmyAction {
    data class SwitchTimeframe(val timeframe: PipexTimeframe) : JimmyAction()
    data class SwitchSymbol(val symbol: String) : JimmyAction()
    data class ToggleScalperMode(val enabled: Boolean) : JimmyAction()
    data class ChatReply(val message: String) : JimmyAction()
}

object JimmyCommandParser {
    private val supportedSymbols = listOf("XAU/USD", "EUR/USD", "NAS100", "US500", "XPT/USD")

    fun parse(rawPrompt: String): JimmyAction {
        val cleaned = rawPrompt.trim().uppercase()

        if (cleaned.contains("SCALPER ON") || cleaned.contains("SCALPER MODE")) {
            return JimmyAction.ToggleScalperMode(true)
        }
        if (cleaned.contains("SCALPER OFF")) {
            return JimmyAction.ToggleScalperMode(false)
        }

        for (sym in supportedSymbols) {
            val compact = sym.replace("/", "")
            if (cleaned.contains(sym) || cleaned.contains(compact)) {
                return JimmyAction.SwitchSymbol(sym)
            }
        }

        for (tf in PipexTimeframe.entries) {
            if (Regex("\\b${tf.label}\\b").containsMatchIn(cleaned)) {
                return JimmyAction.SwitchTimeframe(tf)
            }
        }

        return JimmyAction.ChatReply(
            "Jimmy here (EAT): Ask me to switch timeframe (e.g. 'M5' or 'H4'), switch pair ('XAU/USD', 'EUR/USD', 'NAS100'), toggle scalper mode, or calculate R:R and lot size."
        )
    }
}
