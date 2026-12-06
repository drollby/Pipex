package com.pipex.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class LiveCalendarEvent(
    val dateEat: String,
    val timeEat: String,
    val currency: String,
    val impact: String,
    val title: String,
    val forecast: String,
    val previous: String
)

data class LiveNewsArticle(
    val source: String,
    val publishedEat: String,
    val headline: String,
    val summary: String,
    val link: String
)

object MacroFeedEngine {
    private val eatDateFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.US)
    private val eatTimeFormatter = DateTimeFormatter.ofPattern("HH:mm 'EAT'", Locale.US)

    suspend fun fetchLiveEconomicCalendar(): Pair<List<LiveCalendarEvent>, String> = withContext(Dispatchers.IO) {
        val events = mutableListOf<LiveCalendarEvent>()
        try {
            val conn = (URL("https://nfs.faireconomy.media/ff_calendar_thisweek.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 9000
                readTimeout = 9000
                setRequestProperty("User-Agent", "PipexTerminal/1.0")
            }
            if (conn.responseCode == 200) {
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                if (raw.trim().startsWith("[")) {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        val item = arr.getJSONObject(i)
                        val title = item.optString("title").trim()
                        val country = item.optString("country").trim()
                        val impact = item.optString("impact").trim().ifEmpty { "Low" }
                        val forecast = item.optString("forecast").trim().ifEmpty { "—" }
                        val previous = item.optString("previous").trim().ifEmpty { "—" }
                        val rawDate = item.optString("date").trim()

                        var dateEatStr = "This Week"
                        var timeEatStr = "All Day (EAT)"
                        try {
                            val odt = OffsetDateTime.parse(rawDate)
                            val eatZdt = odt.atZoneSameInstant(EatTimeEngine.eatZone)
                            dateEatStr = eatZdt.format(eatDateFormatter)
                            timeEatStr = eatZdt.format(eatTimeFormatter)
                        } catch (_: Exception) {
                        }

                        if (title.isNotEmpty()) {
                            events.add(
                                LiveCalendarEvent(
                                    dateEat = dateEatStr,
                                    timeEat = timeEatStr,
                                    currency = country,
                                    impact = impact,
                                    title = title,
                                    forecast = forecast,
                                    previous = previous
                                )
                            )
                        }
                    }
                }
            }
            conn.disconnect()
        } catch (e: Exception) {
            return@withContext Pair(emptyList(), "Calendar network error: ${e.message ?: "Check internet"}")
        }

        if (events.isEmpty()) {
            Pair(emptyList(), "Calendar feed rate-limited or empty right now — tap Refresh in a moment.")
        } else {
            Pair(events, "Live weekly calendar synced (${events.size} events in EAT)")
        }
    }

    suspend fun fetchLiveMarketNews(): Pair<List<LiveNewsArticle>, String> = withContext(Dispatchers.IO) {
        val articles = mutableListOf<LiveNewsArticle>()
        val feeds = listOf(
            "MarketWatch" to "https://feeds.content.dowjones.io/public/rss/mw_topstories",
            "Seeking Alpha" to "https://seekingalpha.com/market_currents.xml"
        )

        for ((sourceName, urlStr) in feeds) {
            try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 9000
                    readTimeout = 9000
                    setRequestProperty("User-Agent", "PipexTerminal/1.0")
                }
                if (conn.responseCode == 200) {
                    val xml = conn.inputStream.bufferedReader().use { it.readText() }
                    articles.addAll(parseRssXml(sourceName, xml, limit = 12))
                }
                conn.disconnect()
            } catch (_: Exception) {
            }
        }

        if (articles.isEmpty()) {
            Pair(emptyList(), "Unable to reach live news RSS feeds — verify mobile data/Wi-Fi and tap Refresh.")
        } else {
            Pair(articles, "Live market desk synced (${articles.size} stories in EAT)")
        }
    }

    private fun parseRssXml(source: String, xml: String, limit: Int): List<LiveNewsArticle> {
        val list = mutableListOf<LiveNewsArticle>()
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        var insideItem = false
        var tag = ""
        var title = ""
        var desc = ""
        var pubDate = ""
        var link = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && list.size < limit) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    tag = parser.name.lowercase(Locale.US)
                    if (tag == "item" || tag == "entry") {
                        insideItem = true
                        title = ""
                        desc = ""
                        pubDate = ""
                        link = ""
                    } else if (insideItem && tag == "link") {
                        val href = parser.getAttributeValue(null, "href")
                        if (!href.isNullOrBlank()) link = href
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideItem) {
                        val text = parser.text ?: ""
                        when (tag) {
                            "title" -> title += text
                            "description", "summary" -> desc += text
                            "pubdate", "updated", "published" -> pubDate += text
                            "link" -> if (link.isBlank()) link += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val endTag = parser.name.lowercase(Locale.US)
                    if ((endTag == "item" || endTag == "entry") && insideItem) {
                        insideItem = false
                        val cleanTitle = title.replace(Regex("<[^>]*>"), "").trim()
                        val cleanDesc = desc.replace(Regex("<[^>]*>"), "").trim().take(220)
                        val eatTime = convertRssDateToEat(pubDate.trim())
                        if (cleanTitle.isNotEmpty()) {
                            list.add(
                                LiveNewsArticle(
                                    source = source,
                                    publishedEat = eatTime,
                                    headline = cleanTitle,
                                    summary = cleanDesc.ifEmpty { "Tap link or ask Jimmy to analyze macro impact." },
                                    link = link.trim()
                                )
                            )
                        }
                    }
                    tag = ""
                }
            }
            eventType = parser.next()
        }
        return list
    }

    private fun convertRssDateToEat(raw: String): String {
        if (raw.isBlank()) return "Live (EAT)"
        return try {
            val zdt = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME)
            val eat = zdt.withZoneSameInstant(EatTimeEngine.eatZone)
            eat.format(DateTimeFormatter.ofPattern("dd MMM • HH:mm 'EAT'", Locale.US))
        } catch (_: Exception) {
            try {
                val odt = OffsetDateTime.parse(raw)
                val eat = odt.atZoneSameInstant(EatTimeEngine.eatZone)
                eat.format(DateTimeFormatter.ofPattern("dd MMM • HH:mm 'EAT'", Locale.US))
            } catch (_: Exception) {
                raw.take(22)
            }
        }
    }
}
