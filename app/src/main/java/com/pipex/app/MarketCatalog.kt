package com.pipex.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

enum class MarketCategory(val label: String) {
    ALL("All"),
    MAJORS("FX Majors"),
    CROSSES("FX Crosses"),
    METALS("Metals & Oil"),
    INDICES("Indices"),
    CRYPTO("Crypto")
}

data class MarketInstrument(
    val symbol: String,
    val tvSymbol: String,
    val name: String,
    val category: MarketCategory,
    val defaultEntry: Double,
    val defaultSl: Double,
    val defaultTp: Double,
    val priceStepPerUnit: Double,
    val pipValuePerLotUsd: Double,
    val baseCurrency: String? = null,
    val quoteCurrency: String? = null
)

object MarketCatalog {
    val allInstruments: List<MarketInstrument> = listOf(
        // FX Majors
        MarketInstrument("EUR/USD", "FX:EURUSD", "Euro / US Dollar", MarketCategory.MAJORS, 1.0850, 1.0825, 1.0910, 0.0001, 10.0, "EUR", "USD"),
        MarketInstrument("GBP/USD", "FX:GBPUSD", "British Pound / US Dollar", MarketCategory.MAJORS, 1.2720, 1.2690, 1.2790, 0.0001, 10.0, "GBP", "USD"),
        MarketInstrument("USD/JPY", "FX:USDJPY", "US Dollar / Japanese Yen", MarketCategory.MAJORS, 150.20, 149.70, 151.40, 0.01, 6.65, "USD", "JPY"),
        MarketInstrument("USD/CHF", "FX:USDCHF", "US Dollar / Swiss Franc", MarketCategory.MAJORS, 0.8820, 0.8795, 0.8880, 0.0001, 11.30, "USD", "CHF"),
        MarketInstrument("AUD/USD", "FX:AUDUSD", "Australian Dollar / US Dollar", MarketCategory.MAJORS, 0.6540, 0.6515, 0.6600, 0.0001, 10.0, "AUD", "USD"),
        MarketInstrument("USD/CAD", "FX:USDCAD", "US Dollar / Canadian Dollar", MarketCategory.MAJORS, 1.3950, 1.3920, 1.4020, 0.0001, 7.15, "USD", "CAD"),
        MarketInstrument("NZD/USD", "FX:NZDUSD", "New Zealand Dollar / US Dollar", MarketCategory.MAJORS, 0.5920, 0.5895, 0.5980, 0.0001, 10.0, "NZD", "USD"),

        // FX Crosses
        MarketInstrument("EUR/JPY", "FX:EURJPY", "Euro / Japanese Yen", MarketCategory.CROSSES, 163.00, 162.40, 164.50, 0.01, 6.65, "EUR", "JPY"),
        MarketInstrument("GBP/JPY", "FX:GBPJPY", "British Pound / Japanese Yen", MarketCategory.CROSSES, 191.00, 190.20, 192.80, 0.01, 6.65, "GBP", "JPY"),
        MarketInstrument("EUR/GBP", "FX:EURGBP", "Euro / British Pound", MarketCategory.CROSSES, 0.8530, 0.8505, 0.8590, 0.0001, 12.70, "EUR", "GBP"),
        MarketInstrument("AUD/JPY", "FX:AUDJPY", "Australian Dollar / Japanese Yen", MarketCategory.CROSSES, 98.20, 97.70, 99.40, 0.01, 6.65, "AUD", "JPY"),
        MarketInstrument("EUR/AUD", "FX:EURAUD", "Euro / Australian Dollar", MarketCategory.CROSSES, 1.6580, 1.6530, 1.6700, 0.0001, 6.55, "EUR", "AUD"),

        // Metals & Commodities
        MarketInstrument("XAU/USD", "OANDA:XAUUSD", "Gold Spot / US Dollar", MarketCategory.METALS, 2650.00, 2638.00, 2680.00, 1.0, 1.0),
        MarketInstrument("XAG/USD", "OANDA:XAGUSD", "Silver Spot / US Dollar", MarketCategory.METALS, 31.20, 30.70, 32.40, 0.01, 50.0),
        MarketInstrument("XPT/USD", "OANDA:XPTUSD", "Platinum / US Dollar", MarketCategory.METALS, 965.00, 952.00, 995.00, 1.0, 1.0),
        MarketInstrument("USOIL", "TVC:USOIL", "WTI Crude Oil", MarketCategory.METALS, 69.50, 68.40, 72.00, 0.01, 10.0),
        MarketInstrument("UKOIL", "TVC:UKOIL", "Brent Crude Oil", MarketCategory.METALS, 73.20, 72.10, 75.80, 0.01, 10.0),

        // Indices
        MarketInstrument("NAS100", "CAPITALCOM:US100", "US Tech 100 Index", MarketCategory.INDICES, 20850.0, 20770.0, 21050.0, 1.0, 1.0),
        MarketInstrument("US500", "CAPITALCOM:US500", "S&P 500 Index", MarketCategory.INDICES, 5980.0, 5955.0, 6040.0, 1.0, 1.0),
        MarketInstrument("US30", "CAPITALCOM:US30", "Dow Jones 30 Index", MarketCategory.INDICES, 44200.0, 44050.0, 44550.0, 1.0, 1.0),
        MarketInstrument("GER40", "CAPITALCOM:DE40", "Germany 40 DAX Index", MarketCategory.INDICES, 19450.0, 19370.0, 19650.0, 1.0, 1.0),
        MarketInstrument("UK100", "CAPITALCOM:UK100", "UK 100 FTSE Index", MarketCategory.INDICES, 8280.0, 8240.0, 8370.0, 1.0, 1.0),

        // Crypto
        MarketInstrument("BTC/USD", "BITSTAMP:BTCUSD", "Bitcoin / US Dollar", MarketCategory.CRYPTO, 96500.0, 95200.0, 99500.0, 1.0, 1.0),
        MarketInstrument("ETH/USD", "BITSTAMP:ETHUSD", "Ethereum / US Dollar", MarketCategory.CRYPTO, 3620.0, 3540.0, 3800.0, 1.0, 1.0),
        MarketInstrument("SOL/USD", "COINBASE:SOLUSD", "Solana / US Dollar", MarketCategory.CRYPTO, 235.0, 226.0, 255.0, 0.1, 10.0)
    )

    fun findBySymbol(symbol: String): MarketInstrument {
        val norm = symbol.trim().uppercase()
        return allInstruments.firstOrNull {
            it.symbol.equals(norm, ignoreCase = true) ||
                it.symbol.replace("/", "").equals(norm.replace("/", ""), ignoreCase = true)
        } ?: allInstruments.first { it.symbol == "XAU/USD" }
    }

    suspend fun fetchLiveReferencePrices(): Map<String, Double> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, Double>()
        try {
            val conn = (URL("https://api.frankfurter.dev/v1/latest?base=USD").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val rates = JSONObject(body).optJSONObject("rates")
                if (rates != null) {
                    val eurPerUsd = rates.optDouble("EUR", 0.0)
                    val gbpPerUsd = rates.optDouble("GBP", 0.0)
                    val jpyPerUsd = rates.optDouble("JPY", 0.0)
                    val chfPerUsd = rates.optDouble("CHF", 0.0)
                    val audPerUsd = rates.optDouble("AUD", 0.0)
                    val cadPerUsd = rates.optDouble("CAD", 0.0)
                    val nzdPerUsd = rates.optDouble("NZD", 0.0)

                    if (eurPerUsd > 0) result["EUR/USD"] = 1.0 / eurPerUsd
                    if (gbpPerUsd > 0) result["GBP/USD"] = 1.0 / gbpPerUsd
                    if (jpyPerUsd > 0) result["USD/JPY"] = jpyPerUsd
                    if (chfPerUsd > 0) result["USD/CHF"] = chfPerUsd
                    if (audPerUsd > 0) result["AUD/USD"] = 1.0 / audPerUsd
                    if (cadPerUsd > 0) result["USD/CAD"] = cadPerUsd
                    if (nzdPerUsd > 0) result["NZD/USD"] = 1.0 / nzdPerUsd
                    if (eurPerUsd > 0 && jpyPerUsd > 0) result["EUR/JPY"] = jpyPerUsd / eurPerUsd
                    if (gbpPerUsd > 0 && jpyPerUsd > 0) result["GBP/JPY"] = jpyPerUsd / gbpPerUsd
                    if (eurPerUsd > 0 && gbpPerUsd > 0) result["EUR/GBP"] = gbpPerUsd / eurPerUsd
                    if (audPerUsd > 0 && jpyPerUsd > 0) result["AUD/JPY"] = jpyPerUsd / audPerUsd
                    if (eurPerUsd > 0 && audPerUsd > 0) result["EUR/AUD"] = audPerUsd / eurPerUsd
                }
            }
            conn.disconnect()
        } catch (_: Exception) {
        }

        try {
            val conn = (URL("https://api.coinpaprika.com/v1/tickers?quotes=USD&limit=15").openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
            }
            if (conn.responseCode == 200) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = org.json.JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val sym = obj.optString("symbol")
                    val price = obj.optJSONObject("quotes")?.optJSONObject("USD")?.optDouble("price", 0.0) ?: 0.0
                    if (price > 0.0) {
                        when (sym) {
                            "BTC" -> result["BTC/USD"] = price
                            "ETH" -> result["ETH/USD"] = price
                            "SOL" -> result["SOL/USD"] = price
                        }
                    }
                }
            }
            conn.disconnect()
        } catch (_: Exception) {
        }
        result
    }
}
