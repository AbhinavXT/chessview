package com.abhinavxt.chessview.ui.theme

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Appearance(val label: String) {
    System("System"), Light("Light"), Dark("Dark");

    companion object { fun fromKey(key: String?) = entries.firstOrNull { it.name == key } ?: System }
}

/** The slice of SharedPreferences that [AppSettings] needs, so tests can use a map. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

/** Theme, appearance and batch-analysis depth; each is a StateFlow so the UI recomposes at once, and is saved on change. */
class AppSettings(private val store: KeyValueStore) {
    private val _theme = MutableStateFlow(ThemeChoice.fromKey(store.getString("theme")))
    private val _appearance = MutableStateFlow(Appearance.fromKey(store.getString("appearance")))
    private val _deep = MutableStateFlow(store.getBoolean("analysis.mode.deep", false))
    val theme: StateFlow<ThemeChoice> = _theme
    val appearance: StateFlow<Appearance> = _appearance
    val deepAnalysis: StateFlow<Boolean> = _deep
    private val _keyFilter = MutableStateFlow(store.getString("review.keyFilter") ?: "Me")
    /** Whose key moments the review's star buttons step through: "Me", "Opponent" or "Both". */
    val keyFilter: StateFlow<String> = _keyFilter

    private val _autoAnalyse = MutableStateFlow(store.getBoolean("analysis.auto", true))
    /** Analyse newly imported games on their own while a focus lesson is active. */
    val autoAnalyse: StateFlow<Boolean> = _autoAnalyse

    private val _guessFirst = MutableStateFlow(store.getBoolean("review.guess", true))
    /** Stepping forward stops before each of my own mistakes and asks for a better move first. */
    val guessFirst: StateFlow<Boolean> = _guessFirst
    fun setGuessFirst(v: Boolean) { _guessFirst.value = v; store.putBoolean("review.guess", v) }

    fun setAutoAnalyse(v: Boolean) { _autoAnalyse.value = v; store.putBoolean("analysis.auto", v) }
    fun setTheme(t: ThemeChoice) { _theme.value = t; store.putString("theme", t.key) }
    fun setAppearance(a: Appearance) { _appearance.value = a; store.putString("appearance", a.name) }
    fun setKeyFilter(v: String) { _keyFilter.value = v; store.putString("review.keyFilter", v) }
    fun setDeepAnalysis(v: Boolean) { _deep.value = v; store.putBoolean("analysis.mode.deep", v) }
}
