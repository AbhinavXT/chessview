package com.abhinavxt.chessview.data

import java.util.Locale

private val VALID = Regex("^[a-z0-9_-]{3,25}$")

fun normalise(username: String): String = username.trim().lowercase(Locale.ROOT)

/** Expects a normalised name; also keeps `/`, `?` and `..` out of the request path. */
fun isValid(username: String): Boolean = VALID.matches(username)
