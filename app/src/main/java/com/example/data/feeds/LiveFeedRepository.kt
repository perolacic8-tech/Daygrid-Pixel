package com.example.data.feeds

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.util.concurrent.TimeUnit

data class NewsHeadline(
    val title: String,
    val source: String,
    val link: String?,
    val publishedLabel: String?,
)

data class NbaGameItem(
    val id: String,
    val awayAbbr: String,
    val homeAbbr: String,
    val awayScore: String,
    val homeScore: String,
    val statusText: String,
    val isLive: Boolean,
    val isFinal: Boolean,
    val link: String?,
)

data class LiveFeedsSnapshot(
    val headlines: List<NewsHeadline> = emptyList(),
    val nbaGames: List<NbaGameItem> = emptyList(),
    val newsError: String? = null,
    val nbaError: String? = null,
)

/**
 * Fetches real, zero-key public News RSS headlines and live NBA scoreboard data.
 * Never returns fabricated or static mock entries when offline.
 */
class LiveFeedRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build(),
) {

    suspend fun fetchNews(): Result<List<NewsHeadline>> = withContext(Dispatchers.IO) {
        val sources = listOf(
            "https://www.tagesschau.de/infoservices/alle-meldungen-100~rss2.xml" to "Tagesschau",
            "https://feeds.bbci.co.uk/news/world/rss.xml" to "BBC World",
        )
        var lastError: Throwable? = null
        for ((url, label) in sources) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "DaygridAndroid/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        lastError = IllegalStateException("HTTP ${resp.code} from $label")
                        return@use
                    }
                    val xml = resp.body?.string().orEmpty()
                    val parsed = parseRss(xml, label)
                    if (parsed.isNotEmpty()) {
                        return@withContext Result.success(parsed.take(10))
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("No news headlines available."))
    }

    suspend fun fetchNbaScoreboard(): Result<List<NbaGameItem>> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard")
                .header("User-Agent", "DaygridAndroid/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("NBA scoreboard unavailable (HTTP ${resp.code})"),
                    )
                }
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                val events = root.optJSONArray("events") ?: return@withContext Result.success(emptyList())
                val games = buildList {
                    for (i in 0 until events.length()) {
                        val event = events.optJSONObject(i) ?: continue
                        val id = event.optString("id", "game_$i")
                        val competitions = event.optJSONArray("competitions") ?: continue
                        val comp = competitions.optJSONObject(0) ?: continue
                        val competitors = comp.optJSONArray("competitors") ?: continue

                        var homeAbbr = ""
                        var awayAbbr = ""
                        var homeScore = "0"
                        var awayScore = "0"
                        for (c in 0 until competitors.length()) {
                            val teamObj = competitors.optJSONObject(c) ?: continue
                            val side = teamObj.optString("homeAway")
                            val abbr = teamObj.optJSONObject("team")?.optString("abbreviation").orEmpty()
                            val score = teamObj.optString("score", "0")
                            if (side == "home") {
                                homeAbbr = abbr
                                homeScore = score
                            } else {
                                awayAbbr = abbr
                                awayScore = score
                            }
                        }
                        if (homeAbbr.isBlank() || awayAbbr.isBlank()) continue

                        val statusObj = event.optJSONObject("status")
                        val typeObj = statusObj?.optJSONObject("type")
                        val state = typeObj?.optString("state").orEmpty() // pre, in, post
                        val shortDetail = typeObj?.optString("shortDetail")
                            ?.takeIf { it.isNotBlank() }
                            ?: typeObj?.optString("description").orEmpty()

                        val link = event.optJSONArray("links")
                            ?.optJSONObject(0)
                            ?.optString("href")
                            ?.takeIf { it.startsWith("https://") }

                        add(
                            NbaGameItem(
                                id = id,
                                awayAbbr = awayAbbr,
                                homeAbbr = homeAbbr,
                                awayScore = awayScore,
                                homeScore = homeScore,
                                statusText = shortDetail.ifBlank { state.uppercase() },
                                isLive = state == "in",
                                isFinal = state == "post",
                                link = link,
                            ),
                        )
                    }
                }
                Result.success(games.take(12))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRss(xml: String, sourceLabel: String): List<NewsHeadline> {
        if (xml.isBlank()) return emptyList()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(StringReader(xml))
        }
        val items = mutableListOf<NewsHeadline>()
        var inItem = false
        var title: String? = null
        var link: String? = null
        var pubDate: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && items.size < 12) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase()
                    when {
                        tag == "item" -> {
                            inItem = true
                            title = null
                            link = null
                            pubDate = null
                        }
                        inItem && tag == "title" -> title = readTextSafe(parser)
                        inItem && tag == "link" -> link = readTextSafe(parser)
                        inItem && tag == "pubdate" -> pubDate = readTextSafe(parser)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name?.lowercase() == "item" && inItem) {
                        val cleanTitle = title?.trim()?.replace(Regex("\\s+"), " ").orEmpty()
                        val safeLink = link?.trim()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                        if (cleanTitle.isNotEmpty()) {
                            items.add(
                                NewsHeadline(
                                    title = cleanTitle,
                                    source = sourceLabel,
                                    link = safeLink,
                                    publishedLabel = formatShortRssTime(pubDate),
                                ),
                            )
                        }
                        inItem = false
                    }
                }
            }
            eventType = parser.next()
        }
        return items
    }

    private fun readTextSafe(parser: XmlPullParser): String {
        return try {
            if (parser.next() == XmlPullParser.TEXT) {
                val text = parser.text.orEmpty()
                parser.nextTag()
                text
            } else {
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun formatShortRssTime(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""\b(\d{2}:\d{2})\b""").find(raw)
        return match?.groupValues?.getOrNull(1)
    }
}
