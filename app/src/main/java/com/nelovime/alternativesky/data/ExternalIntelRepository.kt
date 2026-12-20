package com.nelovime.alternativesky.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class ExternalSourceKind(
    val id: String,
    val label: String,
    val endpoint: String,
    val isTelegram: Boolean = false
) {
    ROSAVIATSIA("favt_info", "Росавиация", "https://t.me/s/favt_info", isTelegram = true),
    TASS("tass", "ТАСС", "https://tass.ru/rss/v2.xml"),
    RIA("ria", "РИА", "https://ria.ru/export/rss2/archive/index.xml"),
    INTERFAX("interfax", "Интерфакс", "https://www.interfax.ru/rss"),
    LENTA("lenta", "Лента.ру", "https://lenta.ru/rss");

    companion object {
        fun fromId(id: String?): ExternalSourceKind? = entries.firstOrNull { it.id == id }
    }
}

data class ExternalNewsItem(
    val id: String,
    val source: ExternalSourceKind,
    val title: String,
    val summary: String,
    val url: String,
    val publishedAtMillis: Long,
    val regionName: String?,
    val isAirport: Boolean,
    val isThreat: Boolean
)

data class ExternalIntelSnapshot(
    val items: List<ExternalNewsItem> = emptyList(),
    val sourceStatus: Map<ExternalSourceKind, Boolean> = emptyMap(),
    val fetchedAtMillis: Long = 0L,
    val isLoading: Boolean = false
)

/**
 * Foreground-only fetcher for verified external sources:
 * official Rosaviatsiya operational Telegram web preview (@favt_info) and major Russian news RSS feeds.
 * Cached to disk (10 min TTL) and never invoked from BackgroundMonitor to protect battery life.
 */
object ExternalIntelRepository {

    private const val CACHE_FILE = "external_intel_cache.json"
    private const val CACHE_TTL_MS = 10 * 60_000L

    private val RELEVANT_KEYWORDS = listOf(
        "бпла", "беспилот", "дрон", "ракет", "баллист", "пво",
        "ковёр", "ковер", "аэропорт", "прием и выпуск", "приём и выпуск",
        "ограничения на полет", "ограничения на полёт", "временные ограничения",
        "воздушная тревог", "воздушная опасн", "взрыв", "сбит", "сбили",
        "угроз", "росавиац", "атака", "режим", "опасность атаки"
    )

    private val AIRPORT_KEYWORDS = listOf(
        "аэропорт", "ковёр", "ковер", "прием и выпуск", "приём и выпуск",
        "росавиац", "рейс", "воздушных судов"
    )

    private val THREAT_KEYWORDS = listOf(
        "бпла", "беспилот", "дрон", "ракет", "баллист", "пво",
        "взрыв", "сбит", "сбили", "атак", "тревог", "опасн"
    )

    fun loadCached(context: Context): ExternalIntelSnapshot {
        val file = File(context.applicationContext.cacheDir, CACHE_FILE)
        if (!file.exists()) return ExternalIntelSnapshot()
        return runCatching {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val ts = root.optLong("fetched_at", 0L)
            val statusObj = root.optJSONObject("status") ?: JSONObject()
            val statusMap = buildMap {
                ExternalSourceKind.entries.forEach { src ->
                    if (statusObj.has(src.id)) put(src, statusObj.optBoolean(src.id))
                }
            }
            val arr = root.optJSONArray("items") ?: JSONArray()
            val items = buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val src = ExternalSourceKind.fromId(o.optString("source")) ?: continue
                    val url = o.optString("url").takeIf { it.startsWith("https://") } ?: continue
                    add(
                        ExternalNewsItem(
                            id = o.optString("id"),
                            source = src,
                            title = o.optString("title"),
                            summary = o.optString("summary"),
                            url = url,
                            publishedAtMillis = o.optLong("ts", 0L),
                            regionName = o.optString("region").takeIf { it.isNotBlank() },
                            isAirport = o.optBoolean("is_airport"),
                            isThreat = o.optBoolean("is_threat")
                        )
                    )
                }
            }
            ExternalIntelSnapshot(items = items, sourceStatus = statusMap, fetchedAtMillis = ts)
        }.getOrDefault(ExternalIntelSnapshot())
    }

    private fun saveCache(context: Context, snap: ExternalIntelSnapshot) {
        runCatching {
            val root = JSONObject().apply {
                put("fetched_at", snap.fetchedAtMillis)
                put("status", JSONObject().apply {
                    snap.sourceStatus.forEach { (k, v) -> put(k.id, v) }
                })
                put("items", JSONArray().apply {
                    snap.items.take(80).forEach { item ->
                        put(JSONObject().apply {
                            put("id", item.id)
                            put("source", item.source.id)
                            put("title", item.title)
                            put("summary", item.summary)
                            put("url", item.url)
                            put("ts", item.publishedAtMillis)
                            put("region", item.regionName.orEmpty())
                            put("is_airport", item.isAirport)
                            put("is_threat", item.isThreat)
                        })
                    }
                })
            }
            val file = File(context.applicationContext.cacheDir, CACHE_FILE)
            val tmp = File(file.parentFile, "$CACHE_FILE.tmp")
            tmp.writeText(root.toString(), Charsets.UTF_8)
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    suspend fun fetchAll(
        context: Context,
        force: Boolean = false
    ): ExternalIntelSnapshot = withContext(Dispatchers.IO) {
        val cached = loadCached(context)
        val now = System.currentTimeMillis()
        if (!force && cached.items.isNotEmpty() && (now - cached.fetchedAtMillis) < CACHE_TTL_MS) {
            return@withContext cached
        }

        val results = coroutineScope {
            ExternalSourceKind.entries.map { src ->
                async {
                    val body = downloadText(src.endpoint)
                    if (body.isNullOrBlank()) {
                        src to (false to emptyList())
                    } else {
                        val parsed = if (src.isTelegram) {
                            parseTelegramChannelHtml(src, body)
                        } else {
                            parseRssXml(src, body)
                        }
                        src to (true to parsed)
                    }
                }
            }.awaitAll()
        }

        val statusMap = mutableMapOf<ExternalSourceKind, Boolean>()
        val combined = mutableListOf<ExternalNewsItem>()
        results.forEach { (src, pair) ->
            statusMap[src] = pair.first
            combined.addAll(pair.second)
        }

        // Preserve cached items for any source that failed transiently
        val failedSources = statusMap.filterValues { !it }.keys
        if (failedSources.isNotEmpty() && cached.items.isNotEmpty()) {
            combined.addAll(cached.items.filter { it.source in failedSources })
        }

        val deduped = combined
            .distinctBy { it.url.ifBlank { "${it.source.id}_${it.title}" } }
            .sortedByDescending { it.publishedAtMillis }
            .take(80)

        val snap = ExternalIntelSnapshot(
            items = deduped,
            sourceStatus = statusMap,
            fetchedAtMillis = now,
            isLoading = false
        )
        saveCache(context, snap)
        snap
    }

    internal fun parseTelegramChannelHtml(
        source: ExternalSourceKind,
        html: String
    ): List<ExternalNewsItem> {
        val postRegex = Regex("""data-post="([^"]+)"(.*?)(?=data-post="|\Z)""", RegexOption.DOT_MATCHES_ALL)
        val textRegex = Regex("""tgme_widget_message_text[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
        val timeRegex = Regex("""<time[^>]+datetime="([^"]+)"""")

        return postRegex.findAll(html).mapNotNull { match ->
            val postId = match.groupValues[1].trim()
            val block = match.groupValues[2]
            val rawTextHtml = textRegex.find(block)?.groupValues?.get(1) ?: return@mapNotNull null
            val cleaned = cleanHtml(rawTextHtml)
                .replace("Говорит Росавиация", "")
                .replace("| MAX", "")
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (cleaned.length < 15) return@mapNotNull null
            val timeIso = timeRegex.find(block)?.groupValues?.get(1).orEmpty()
            val ts = parseIsoDate(timeIso)
            val url = "https://t.me/$postId"
            val low = cleaned.lowercase()
            val isAirport = AIRPORT_KEYWORDS.any { it in low }
            val isThreat = THREAT_KEYWORDS.any { it in low }
            // Keep all Rosaviatsiya operational posts (airport closures/lifts & flight restrictions)
            val title = cleaned.take(110).let { if (cleaned.length > 110) "$it…" else it }
            val region = detectRegion(cleaned)
            ExternalNewsItem(
                id = "tg_$postId",
                source = source,
                title = title,
                summary = cleaned,
                url = url,
                publishedAtMillis = ts,
                regionName = region,
                isAirport = isAirport || source == ExternalSourceKind.ROSAVIATSIA,
                isThreat = isThreat
            )
        }.toList().sortedByDescending { it.publishedAtMillis }.take(18)
    }

    internal fun parseRssXml(
        source: ExternalSourceKind,
        xml: String
    ): List<ExternalNewsItem> {
        val items = mutableListOf<ExternalNewsItem>()
        runCatching {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xml))

            var inItem = false
            var tag = ""
            var title = ""
            var link = ""
            var desc = ""
            var pubDate = ""

            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.lowercase()
                        if (name == "item") {
                            inItem = true
                            title = ""
                            link = ""
                            desc = ""
                            pubDate = ""
                        } else if (inItem) {
                            tag = name
                        }
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT -> {
                        if (inItem) {
                            val txt = parser.text.orEmpty()
                            when (tag) {
                                "title" -> title += txt
                                "link" -> link += txt
                                "description" -> desc += txt
                                "pubdate" -> pubDate += txt
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.lowercase()
                        if (name == "item" && inItem) {
                            val cleanTitle = cleanHtml(title).trim()
                            val cleanDesc = cleanHtml(desc).trim()
                            val cleanLink = link.trim()
                            val combined = "$cleanTitle $cleanDesc".lowercase()
                            val relevant = RELEVANT_KEYWORDS.any { it in combined }
                            if (relevant && cleanTitle.isNotBlank() && cleanLink.startsWith("https://")) {
                                items.add(
                                    ExternalNewsItem(
                                        id = "${source.id}_${cleanLink.hashCode()}",
                                        source = source,
                                        title = cleanTitle,
                                        summary = cleanDesc.take(360),
                                        url = cleanLink,
                                        publishedAtMillis = parseRfc822Date(pubDate.trim()),
                                        regionName = detectRegion("$cleanTitle $cleanDesc"),
                                        isAirport = AIRPORT_KEYWORDS.any { it in combined },
                                        isThreat = THREAT_KEYWORDS.any { it in combined }
                                    )
                                )
                            }
                            inItem = false
                            tag = ""
                        } else if (inItem) {
                            tag = ""
                        }
                    }
                }
                event = parser.next()
            }
        }
        return items.sortedByDescending { it.publishedAtMillis }.take(20)
    }

    private fun downloadText(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 7_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 alternative.sky/1.2")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun cleanHtml(raw: String): String {
        return raw
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&#39;", "'")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun detectRegion(text: String): String? {
        val low = text.lowercase()
        GeoCatalog.regionCentroids.keys.forEach { region ->
            val stem = region.lowercase()
                .replace(" область", "")
                .replace(" край", "")
                .replace("республика ", "")
            if (stem.length >= 4 && stem in low) {
                return GeoCatalog.normalizeRegionName(region)
            }
        }
        GeoCatalog.cities.forEach { city ->
            val n = city.name.lowercase()
            if (n.length >= 4 && n in low) {
                return city.region
            }
        }
        return null
    }

    private fun parseRfc822Date(raw: String): Long {
        if (raw.isBlank()) return 0L
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss Z"
        )
        for (fmt in formats) {
            runCatching {
                val sdf = SimpleDateFormat(fmt, Locale.ENGLISH)
                sdf.parse(raw)?.time?.let { return it }
            }
        }
        return 0L
    }

    private fun parseIsoDate(raw: String): Long {
        if (raw.isBlank()) return 0L
        val normalized = raw.replace(Regex("""\.\d+"""), "").replace("Z", "+0000")
            .replace(Regex("""([+-]\d{2}):(\d{2})$"""), "$1$2")
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.ENGLISH).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            sdf.parse(normalized)?.time ?: 0L
        }.getOrDefault(0L)
    }
}
