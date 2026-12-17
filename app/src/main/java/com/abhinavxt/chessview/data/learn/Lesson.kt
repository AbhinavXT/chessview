package com.abhinavxt.chessview.data.learn

enum class Area { OPENING, MIDDLEGAME, ENDGAME, TACTICS }

/** `name` is the stored key. R1 has checkers for five; the rest arrive with R2. */
enum class LessonId {
    DEVELOP_CASTLE, CLEAN_OPENING, REPERTOIRE,
    TRADES, ROOK_FILES, ALERT_WHEN_WINNING,
    KING_ACTIVE, CONVERT_ENDGAME, TECHNIQUE,
    NO_HANGING, ANSWER_THREATS, TAKE_CHANCES, CLOCK_RESERVE,
}

/** Every threshold the checkers use. Win percentages are from the tracked player's side. */
object LessonRules {
    const val DEVELOP_BY_MOVE = 10 // castle and develop within this many of my moves
    const val MAX_MINORS_HOME = 1 // minor pieces still on their start squares that still count as developed
    const val WINNING_WIN = 75.0 // "clearly better": from here a bad move counts against ALERT_WHEN_WINNING
    const val ENDGAME_WIN = 85.0 // a winning endgame, for CONVERT_ENDGAME
    const val ENDGAME_CONSECUTIVE = 2 // my consecutive moves that must show it
    const val HANG_MIN_MOVES = 10 // NO_HANGING applies to games of at least this many of my moves (or any hung piece)
    const val CLOCK_SHARE = 0.10 // of the base time
    const val CLOCK_MIN_MOVES = 10 // my moves for CLOCK_RESERVE to apply (unless I lost on time)
    const val TRADE_MIN_VALUE = 3 // a trade swaps pieces worth at least this (minor piece or more)
    const val TRADE_VALUE_GAP = 1 // the two pieces of a trade differ in value by at most this
    const val TRADE_BALANCE = 2 // material lead or deficit that makes a trade matter
    const val AHEAD_MOVES = 6 // my moves ahead in material after which TRADES expects a trade (or a win)
    const val ROOK_MIN_PLIES = 16 // middlegame plies for ROOK_FILES to apply
    const val KING_MIN_MOVES = 6 // my queenless endgame moves for KING_ACTIVE to apply
    const val KING_WINDOW = 8 // my first moves of it in which the king should become active
    const val TECHNIQUE_WIN = 85.0 // my win% at entry that makes a win the expected result
    const val TECHNIQUE_LOSS = 15.0 // my win% at entry at or below which a loss is expected
    const val CLEAN_MOVES = 12 // CLEAN_OPENING: no bad move among my first this many
    const val REPERTOIRE_MOVES = 8 // REPERTOIRE: my first this many moves
    const val REPERTOIRE_MIN_GAMES = 3 // games through a position before it counts as known
    const val REPERTOIRE_TOP_SHARE = 0.6 // share of those games the usual move needs
    const val MAX_GOOD_EVIDENCE = 2 // ANSWER_THREATS and TAKE_CHANCES show at most this many good moments
    const val MAX_EVIDENCE = 5
    const val MAX_BAD_AFTER_LOW_CLOCK = 3
}

sealed interface Practice {
    data class LichessTheme(val theme: String, val label: String) : Practice
    data class Drill(val drillId: String) : Practice
    data object RepertoireDrill : Practice
    data object YourExamples : Practice
}

/** A position written for a lesson. [move] is the move to find, in UCI, when there is one. */
data class Example(val fen: String, val caption: String, val move: String? = null)

/** Static lesson text, in our own words. [how] is the checklist to run at the board; [checkedHow] repeats the checker's wording. */
data class Lesson(
    val id: LessonId, val area: Area, val title: String, val rule: String, val why: String,
    val how: List<String>, val mistakes: List<String>, val checkedHow: String,
    val practice: List<Practice>, val examples: List<Example>, val learnAfter: Int,
)
