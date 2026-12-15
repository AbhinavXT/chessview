package com.abhinavxt.chessview.data.chesscom

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ChessComClient(private val userAgent: String) : ChessComApi {

    override suspend fun archiveUrls(username: String): List<String> {
        val url = archivesUrl(username)
        val fetched = get(url, null, ChessComJson::parseArchives) as? Fetched.Fresh ?: error("304 without If-None-Match: $url")
        return fetched.body
    }

    override suspend fun monthGames(archiveUrl: String, etag: String?): Fetched<List<ChessComGame>> =
        get(archiveUrl, etag, ChessComJson::parseMonth)

    /** [decode] reads the body straight off the stream, so a large month is never held as one big string. */
    private suspend fun <T> get(url: String, etag: String?, decode: (InputStream) -> T): Fetched<T> = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            if (etag != null) conn.setRequestProperty("If-None-Match", etag)
            when (val code = conn.responseCode) {
                200 -> Fetched.Fresh(conn.inputStream.use(decode), conn.getHeaderField("ETag"))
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
