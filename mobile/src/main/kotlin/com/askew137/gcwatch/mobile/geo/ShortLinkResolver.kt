package com.askew137.gcwatch.mobile.geo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Follows a short map link (maps.app.goo.gl, mapy.com/s/…) until an address carries the coordinates.
 * Only Google Maps and Mapy.com are ever contacted, over https; redirects are followed by hand so that
 * it can stop early and step over Google's consent page without answering it.
 */
internal object ShortLinkResolver {

    private val client by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            // A dead IPv6 route must not eat the whole time: the next address gets its turn after 5 s.
            .connectTimeout(5, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private const val MAX_HOPS = 8
    private const val MAX_PAGE_BYTES = 2_000_000L

    /** @return the position and the last address seen (it often carries the name), or null if none was found. */
    suspend fun resolve(start: String): Pair<SharedPosition, String>? = withContext(Dispatchers.IO) {
        var url = start.replaceFirst("http://", "https://")
        var fallback: Pair<SharedPosition, String>? = null
        // Set once a named place is being looked up: its id and its own address (which carries the name).
        var place: Pair<SharedLocationParser.Place, String>? = null
        for (hop in 0 until MAX_HOPS) {
            val uri = SharedLocationParser.parseUri(url) ?: break
            val host = uri.host?.lowercase() ?: break
            if (uri.scheme != "https" || !(SharedLocationParser.isGoogle(host) || SharedLocationParser.isMapy(host))) break
            if (host.startsWith("consent.")) {
                url = SharedLocationParser.query(uri)["continue"] ?: break
                continue
            }
            SharedLocationParser.fromUrl(url)?.let {
                if (!it.approximate) return@withContext it to url
                fallback = it to url
            }
            if (place == null) {
                SharedLocationParser.placeIn(url)?.let {
                    place = it to url
                    url = it.lookupUrl
                }
                if (place != null) continue
            }
            try {
                client.newCall(Request.Builder().url(url).header("Accept-Language", "en").build()).execute().use { response ->
                    val next = response.header("Location")
                    if (response.isRedirect && next != null) {
                        url = response.request.url.resolve(next)?.toString() ?: next
                    } else {
                        place?.let { (wanted, address) ->
                            if (response.isSuccessful) {
                                val page = response.peekBody(MAX_PAGE_BYTES).string()
                                SharedLocationParser.fromPlacePage(page, wanted)?.let { return@withContext it to address }
                            }
                        }
                        return@withContext fallback
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "ShortLinkResolver: %s", url)
                if (fallback == null) throw e
                return@withContext fallback
            }
        }
        fallback
    }
}
