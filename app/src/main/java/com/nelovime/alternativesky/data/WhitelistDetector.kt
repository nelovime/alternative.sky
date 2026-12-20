package com.nelovime.alternativesky.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object WhitelistDetector {

    private val WHITELIST_URLS = listOf(
        "https://ya.ru/",
        "https://vk.com/",
        "https://max.ru/"
    )

    private val FOREIGN_CHECK_URLS = listOf(
        "https://www.gstatic.com/generate_204",
        "https://tiles.openfreemap.org/planet"
    )

    private const val RU_TILE_CHECK_URL =
        "https://tile2.maps.2gis.com/tiles?x=0&y=0&z=0&ts=online_hd"

    private const val PROBE_CACHE_TTL_MS = 4 * 60_000L
    private const val BACKGROUND_PROBE_CACHE_TTL_MS = 30 * 60_000L

    @Volatile
    private var cachedProbeAtMs: Long = 0L

    @Volatile
    private var cachedForeignOk: Boolean = true

    @Volatile
    private var cachedWhitelistOk: Boolean = true

    @Volatile
    private var cachedRuTilesOk: Boolean = true

    suspend fun probeNetwork(
        radarApiReachable: Boolean,
        settings: SkySettings,
        forceProbe: Boolean = false,
        isBackground: Boolean = false
    ): NetworkStatusInfo = withContext(Dispatchers.IO) {
        if (settings.forceWhitelistMode || !settings.autoWhitelistMode) {
            return@withContext classify(
                radarApiReachable = radarApiReachable,
                foreignOk = radarApiReachable,
                whitelistOk = radarApiReachable,
                settings = settings,
                ruTilesOk = if (settings.forceWhitelistMode && !isBackground) {
                    checkUrlReachable(RU_TILE_CHECK_URL, 3000)
                } else radarApiReachable
            )
        }

        // In background polling, never wake the radio for 6 extra probe URLs when the radar API works
        if (isBackground && radarApiReachable) {
            return@withContext NetworkStatusInfo(
                mode = NetworkMode.ONLINE,
                radarApiReachable = true,
                foreignTilesReachable = cachedForeignOk,
                whitelistReachable = cachedWhitelistOk,
                ruTilesReachable = cachedRuTilesOk
            )
        }

        val now = System.currentTimeMillis()
        val ttlMs = if (isBackground) BACKGROUND_PROBE_CACHE_TTL_MS else PROBE_CACHE_TTL_MS
        val canReuseCache = !forceProbe &&
            cachedProbeAtMs > 0L &&
            (now - cachedProbeAtMs) < ttlMs &&
            (radarApiReachable || isBackground)

        if (canReuseCache) {
            return@withContext classify(
                radarApiReachable = radarApiReachable,
                foreignOk = cachedForeignOk,
                whitelistOk = cachedWhitelistOk,
                settings = settings,
                ruTilesOk = cachedRuTilesOk
            )
        }

        coroutineScope {
            val foreignDeferred = async {
                FOREIGN_CHECK_URLS.any { checkUrlReachable(it, 3500) }
            }
            val whitelistDeferred = async {
                WHITELIST_URLS.any { checkUrlReachable(it, 3500) }
            }

            val foreignOk = foreignDeferred.await()
            val whitelistOk = whitelistDeferred.await()
            val ruTilesOk = if (!foreignOk || !radarApiReachable) {
                checkUrlReachable(RU_TILE_CHECK_URL, 3000)
            } else {
                true
            }
            cachedForeignOk = foreignOk
            cachedWhitelistOk = whitelistOk
            cachedRuTilesOk = ruTilesOk
            cachedProbeAtMs = now

            classify(
                radarApiReachable = radarApiReachable,
                foreignOk = foreignOk,
                whitelistOk = whitelistOk,
                settings = settings,
                ruTilesOk = ruTilesOk
            )
        }
    }

    /** Pure classification of probe results into an explicit network mode. */
    internal fun classify(
        radarApiReachable: Boolean,
        foreignOk: Boolean,
        whitelistOk: Boolean,
        settings: SkySettings,
        ruTilesOk: Boolean = true
    ): NetworkStatusInfo {
        if (settings.forceWhitelistMode) {
            val tileHint = if (ruTilesOk) {
                "используются российские тайлы 2GIS и локальные контуры регионов."
            } else {
                "тайлы 2GIS тоже недоступны — показана офлайн-карта регионов из памяти приложения."
            }
            return NetworkStatusInfo(
                mode = NetworkMode.WHITELIST_SUSPECTED,
                radarApiReachable = radarApiReachable,
                foreignTilesReachable = false,
                whitelistReachable = true,
                ruTilesReachable = ruTilesOk,
                message = "Включён режим «Белые списки»: зарубежные тайлы отключены, $tileHint"
            )
        }

        if (!settings.autoWhitelistMode) {
            return NetworkStatusInfo(
                mode = if (radarApiReachable) NetworkMode.ONLINE else NetworkMode.OFFLINE,
                radarApiReachable = radarApiReachable,
                foreignTilesReachable = radarApiReachable,
                whitelistReachable = radarApiReachable,
                ruTilesReachable = ruTilesOk
            )
        }

        return when {
            radarApiReachable && foreignOk -> NetworkStatusInfo(
                mode = NetworkMode.ONLINE,
                radarApiReachable = true,
                foreignTilesReachable = true,
                whitelistReachable = whitelistOk,
                ruTilesReachable = ruTilesOk,
                message = ""
            )
            whitelistOk && (!foreignOk || !radarApiReachable) -> {
                val tileMsg = if (ruTilesOk) {
                    "Подложка переключена на российские тайлы 2GIS."
                } else {
                    "Тайлы 2GIS недоступны — работает встроенная офлайн-карта регионов."
                }
                NetworkStatusInfo(
                    mode = NetworkMode.WHITELIST_SUSPECTED,
                    radarApiReachable = radarApiReachable,
                    foreignTilesReachable = false,
                    whitelistReachable = true,
                    ruTilesReachable = ruTilesOk,
                    message = if (radarApiReachable) {
                        "Зарубежные сервисы и тайлы недоступны — подозрение на «белые списки». $tileMsg"
                    } else {
                        "Российские сайты доступны, но сервер радара не отвечает — подозрение на «белые списки». $tileMsg Показан последний сохранённый кэш."
                    }
                )
            }
            radarApiReachable -> NetworkStatusInfo(
                mode = NetworkMode.ONLINE,
                radarApiReachable = true,
                foreignTilesReachable = false,
                whitelistReachable = false,
                ruTilesReachable = ruTilesOk,
                message = ""
            )
            else -> NetworkStatusInfo(
                mode = NetworkMode.OFFLINE,
                radarApiReachable = false,
                foreignTilesReachable = false,
                whitelistReachable = false,
                ruTilesReachable = ruTilesOk,
                message = "Нет доступа к интернету. Показаны сохранённые данные и встроенная карта регионов."
            )
        }
    }

    private fun checkUrlReachable(url: String, timeoutMs: Int): Boolean {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "alternative.sky/1.0")
            }
            try {
                val code = conn.responseCode
                code in 100..499
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
