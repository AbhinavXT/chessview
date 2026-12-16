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
    const val MAX_EVIDENCE = 5
    const val MAX_BAD_AFTER_LOW_CLOCK = 3
}
