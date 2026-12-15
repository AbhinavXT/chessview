package com.abhinavxt.chessview.data.chesscom

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ChessComClient(private val userAgent: String) : ChessComApi {

    override suspend fun archiveUrls(username: String): List<String> {
        val url = archivesUrl(username)
        val fetched = get(url, null) as? Fetched.Fresh ?: error("304 without If-None-Match: $url")
        return ChessComJson.parseArchives(fetched.body)
    }

    override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> =
        when (val f = get(archiveUrl, etag)) {
            is Fetched.NotModified -> Fetched.NotModified
            is Fetched.Fresh -> Fetched.Fresh(ChessComJson.parseMonth(f.body), f.etag)
        }

    private suspend fun get(url: String, etag: String?): Fetched<String> = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            if (etag != null) conn.setRequestProperty("If-None-Match", etag)
            when (val code = conn.responseCode) {
                200 -> Fetched.Fresh(conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }, conn.getHeaderField("ETag"))
                304 -> Fetched.NotModified
                else -> throw ChessComHttpException(code, url)
            }
        } finally {
            conn.disconnect()
        }
    }
}

/** Percent-encodes the name as one path segment, so `/`, `?` or `..` cannot change the path or query. */
internal fun archivesUrl(username: String): String {
    val segment = URLEncoder.encode(username.lowercase(Locale.ROOT), "UTF-8").replace("+", "%20").replace(".", "%2E") // dots too, so ".." is not a path segment
    return "https://api.chess.com/pub/player/$segment/games/archives"
}
