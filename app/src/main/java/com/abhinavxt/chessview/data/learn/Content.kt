package com.abhinavxt.chessview.data.learn

import com.abhinavxt.chessview.data.learn.Practice.Drill
import com.abhinavxt.chessview.data.learn.Practice.LichessTheme
import com.abhinavxt.chessview.data.learn.Practice.RepertoireDrill
import com.abhinavxt.chessview.data.learn.Practice.YourExamples

private val FORKS = LichessTheme("fork", "Fork puzzles")

val LESSONS: List<Lesson> = listOf(
    Lesson(
        LessonId.DEVELOP_CASTLE, Area.OPENING, "Develop and castle by move 10",
        "Get your knights and bishops out, then castle, before move 10.",
        "Pieces on their starting squares do nothing. Your king is safest tucked behind pawns, and castling also brings a rook " +
            "into play. Most club games are lost because one side attacks while the other is still getting ready.",
        listOf(
            "Each move, ask: can a knight or bishop that is still at home come out to a good square?",
            "Knights first, then bishops. Don't move the same piece twice unless it is attacked or wins something.",
            "Castle as soon as the squares between king and rook are empty and the king is not in danger.",
            "Check at move 8: is my king still on e1 or e8? If so, castle now.",
        ),
        listOf(
            "Moving the queen out early, so the opponent gains time by attacking it.",
            "Pushing side pawns (a, h) while the knights and bishops sit at home.",
            "Keeping the king in the middle because the position looks calm. It rarely stays calm.",
        ),
        "After your 10th move we look for castling and at most one knight or bishop still on its starting square. " +
            "It is skipped if the game was shorter than that or did not start from the usual position. " +
            "If you did not pass, it is also skipped when a queen was off the board by then, or when you had not castled and your king had to move out of check.",
        listOf(YourExamples),
        listOf(Example("r1bqk1nr/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 4 4",
            "White has developed three pieces. The king is next: castle.", "e1g1")),
        5,
    ),
    Lesson(
        LessonId.CLEAN_OPENING, Area.OPENING, "No mistakes in the first 12 moves",
        "Play your first 12 moves without a mistake or blunder.",
        "Games between club players are often decided early, by a piece dropped or a trap walked into. " +
            "If your first 12 moves are clean, you reach the middlegame level and the better player wins on skill.",
        listOf(
            "Before each move, name what it develops, controls or defends. If you can't, look for another move.",
            "Check what your opponent's last move attacks, even in a book line.",
            "When the opponent leaves your usual line, stop and think instead of playing from memory.",
            "Never take a free pawn before checking what it opens up for the opponent.",
        ),
        listOf(
            "Playing a line from memory after the opponent has already left it.",
            "Grabbing a pawn with the queen and losing time or the queen.",
            "Ignoring a one-move threat because the position looks like a known opening.",
        ),
        "We look at your first 12 moves for any Mistake or Blunder. We also point out the move where you left the book.",
        listOf(LichessTheme("attackingF2F7", "Attacking f2 or f7 puzzles"), RepertoireDrill, YourExamples),
        emptyList(), 5,
    ),
    Lesson(
        LessonId.REPERTOIRE, Area.OPENING, "Know your repertoire to move 8",
        "Play the same first eight moves each time you reach a position you know.",
        "Playing the same lines again and again means you spot the plans and traps without thinking, and you save " +
            "both time and effort for the middlegame. Switching lines every game keeps you at the start.",
        listOf(
            "Pick one setup as White and one answer to 1.e4 and 1.d4 as Black.",
            "Learn your lines by playing the repertoire drill, not by reading.",
            "When you leave your line on purpose, write down why.",
            "After a game, open the Explorer and check where you left your usual line.",
        ),
        listOf(
            "Trying a new opening every game.",
            "Learning moves without the ideas, so one surprise ends your preparation.",
            "Copying a line you don't understand because a stronger player played it.",
        ),
        "We compare your first 8 moves with your earlier games of the same colour. Where you usually play one move " +
            "(at least 3 games, 60% or more) and played another, that is flagged. It is a rule of thumb about habit, " +
            "not about whether the move was good.",
        listOf(RepertoireDrill, YourExamples),
        emptyList(), 3,
    ),
    Lesson(
        LessonId.TRADES, Area.MIDDLEGAME, "Trade when ahead, not when behind",
        "Offer trades when you are ahead in material. Avoid them when you are behind.",
        "Each trade makes the extra material count for more and leaves the opponent fewer pieces to attack with. " +
            "When you are behind, trades help the side with more, and you need pieces on the board for counterplay.",
        listOf(
            "Count material for both sides before you capture. Pawn is 1, minor piece 3, rook 5, queen 9.",
            "Ahead by 2 or more: look for a safe trade of equal pieces, especially queens.",
            "Behind by 2 or more: keep pieces on, and don't take if the recapture simplifies the position.",
            "Level: trade only if it helps your plan, such as removing a defender or an attacker.",
        ),
        listOf(
            "Trading pieces because the position is tense and you want it over.",
            "Swapping off your own best attacking piece when you are behind.",
            "Forgetting to count after a trade that was not equal.",
        ),
        "After the opening we look at your captures answered by a recapture. A trade made when you were 2 or more " +
            "points behind counts against you, unless the engine rated the move best or close to it. A trade made when ahead counts for you.",
        listOf(YourExamples), emptyList(), 3,
    ),
    Lesson(
        LessonId.ROOK_FILES, Area.MIDDLEGAME, "Rooks on open files",
        "Put your rooks on open or half-open files.",
        "Rooks are strong when they have long lines to move along. A file without pawns lets a rook reach the " +
            "opponent's back ranks and weak pawns. A rook behind your own pawn does nothing.",
        listOf(
            "Look for files with no pawns (open) or none of yours (half-open).",
            "Move a rook there when you can do it safely, and double the rooks if you can.",
            "Check the file leads somewhere: an enemy pawn to attack or a square to enter.",
            "Challenge an enemy rook on the file only when the trade suits you.",
        ),
        listOf(
            "Leaving both rooks on their first squares until the endgame.",
            "Putting a rook on an open file that the opponent controls and can trade off.",
            "Opening a file that helps the opponent more than you.",
        ),
        "In the middlegame we look for an open or half-open file and whether a rook of yours stood on one after one of your moves. " +
            "This is a rule of thumb, and some positions are better without it.",
        listOf(YourExamples),
        listOf(Example("4r1k1/5ppp/8/8/8/8/PP3PPP/R5K1 w - - 0 1",
            "The d-file has no pawns. Bring the rook onto it.", "a1d1")),
        3,
    ),
    Lesson(
        LessonId.ALERT_WHEN_WINNING, Area.MIDDLEGAME, "Stay alert when you're winning",
        "When you are clearly better, check twice before each move.",
        "Many games are lost from won positions. You relax, play fast and miss the one reply that turns it around. " +
            "A won position needs the same care as a tense one, because it is easy to throw away.",
        listOf(
            "When you feel winning, slow down. It is the moment you are most likely to blunder.",
            "Before each move, ask what their best reply is, not only what you want to do.",
            "Prefer simple moves that keep your extra material safe, and trade the opponent's active pieces.",
            "Look for checks, captures and threats against you first, then your plan.",
        ),
        listOf(
            "Going for a flashy finish instead of the safe move.",
            "Playing fast because the opponent is also playing fast.",
            "Leaving a piece loose because the opponent seems beaten.",
        ),
        "We look for a move where you were clearly better (75% win chance or more). If a Mistake, Miss or Blunder follows from there, " +
            "it counts against you. Otherwise it counts for you. If you lost from there without a clear mistake, it is skipped.",
        listOf(LichessTheme("defensiveMove", "Defensive move puzzles"), LichessTheme("hangingPiece", "Hanging piece puzzles"), YourExamples),
        emptyList(), 3,
    ),
    Lesson(
        LessonId.KING_ACTIVE, Area.ENDGAME, "Activate your king",
        "When the queens are off, march your king toward the centre.",
        "With few pieces on the board your king is no longer in danger, and it becomes a strong piece. " +
            "A king in the centre can attack pawns, support your own and stop the opponent's king getting in first.",
        listOf(
            "As soon as the queens are traded, ask: is my king safe? Usually it is.",
            "Walk it toward the middle or toward the pawns that matter.",
            "Keep it off squares where it can be checked with a gain of time for the opponent.",
            "Race the opponent's king: the one who reaches the key squares first often wins.",
        ),
        listOf(
            "Leaving the king on g1 or g8 and moving pawns instead.",
            "Moving the king into a knight fork or a rook check.",
            "Forgetting that with queens still on, the king needs to stay safe.",
        ),
        "From the first position with no queens we look at your first 8 moves. Your king should reach the centre " +
            "(c3 to f6), your fourth rank or beyond, or a square next to an enemy pawn.",
        listOf(LichessTheme("pawnEndgame", "Pawn endgames"), LichessTheme("rookEndgame", "Rook endgames"), Drill("kpk-win"), Drill("outside"), Drill("lucena"), YourExamples),
        listOf(Example("8/8/4k3/5p2/8/8/5PK1/8 w - - 0 1",
            "The black king is already in the middle. Bring the white king to the centre too.", "g2f3")),
        3,
    ),
    Lesson(
        LessonId.CONVERT_ENDGAME, Area.ENDGAME, "Convert winning endgames",
        "Turn a won endgame into a win with calm, simple moves.",
        "An extra pawn or piece in an endgame wins, but only if you don't give it back. " +
            "A won endgame is often drawn by a hurry or a moment of carelessness, not by the opponent's skill.",
        listOf(
            "First stop the opponent's counterplay: their passed pawn, their active rook, a stalemate trick.",
            "Make your king active, then push your passed pawn with its support.",
            "Don't rush. Check each move for a check, a capture or a pawn push that you may have missed.",
            "Watch the clock: a won position lost on time is still a loss.",
        ),
        listOf(
            "Pushing pawns without the king's help.",
            "Allowing a rook swap into a drawn pawn ending, or stalemate with a lone king.",
            "Playing too fast because the result looks certain.",
        ),
        "We look for two of your moves in a row in an endgame where you had a win chance of 85% or more. " +
            "It counts as right if you won the game. Otherwise we point out your move that let it go, or a loss on time.",
        listOf(LichessTheme("promotion", "Promotion puzzles"), LichessTheme("advancedPawn", "Advanced pawn puzzles"), YourExamples),
        emptyList(), 3,
    ),
    Lesson(
        LessonId.TECHNIQUE, Area.ENDGAME, "Basic endgame technique",
        "Know how to win, and how to draw, the simplest endgames.",
        "A king and rook against a king, or a king and queen against a king, are wins you must be able to finish. " +
            "Pawn endings are decided by a few ideas that take an evening to learn and are used for life.",
        listOf(
            "Learn the mate with king and queen, then with king and rook, and practise it until it is automatic.",
            "For king and pawn against king, learn the key squares and the opposition.",
            "In rook endings, keep the rook behind a passed pawn and the king in front of it.",
            "Practise each one until you can do it without thinking.",
        ),
        listOf(
            "Giving stalemate with king and queen against a lone king.",
            "Pushing a pawn too soon and losing the opposition.",
            "Not knowing which pawn endings are drawn, then trading into them.",
        ),
        "We look for one of these endings in your game: king and pawn against king, king and rook against king or with a pawn each, " +
            "or king and queen against king. We compare how it ended with what it should be. It rarely comes up, " +
            "so Didn't come up is normal.",
        listOf(LichessTheme("pawnEndgame", "Pawn endgames"), LichessTheme("rookEndgame", "Rook endgames"), Drill("kqk"), Drill("krk"), Drill("kpk-draw"), Drill("philidor"), YourExamples),
        listOf(Example("7k/8/6K1/8/8/8/8/R7 w - - 0 1",
            "King and rook against king. The king takes away the escape squares, the rook finishes it.", "a1a8")),
        3,
    ),
    Lesson(
        LessonId.NO_HANGING, Area.TACTICS, "Blunder check: don't hang pieces",
        "Before you move, check that none of your pieces can be taken for free.",
        "At club level most games are decided by a piece left undefended. A short check before every move " +
            "catches nearly all of these and is the cheapest rating gain there is.",
        listOf(
            "Before you let go of a piece: which of my pieces can be taken?",
            "Is each one defended at least as often as it is attacked?",
            "After their reply, ask again: what did their move attack?",
            "Do the same check for the piece you are about to move, and for the one it was defending.",
        ),
        listOf(
            "Moving a defender away and leaving another piece loose.",
            "Only looking at your own plan, not at what the last move attacked.",
            "Playing quickly in a simple position, which is exactly when hung pieces happen.",
        ),
        "We look at your flawed moves for one that left a piece to be taken. " +
            "It applies to games of 10 moves or more, or any game where you hung a piece. It is a simple check of what was undefended, so a long exchange can fool it.",
        listOf(LichessTheme("hangingPiece", "Hanging piece puzzles"), YourExamples),
        listOf(Example("6k1/5ppp/8/1b6/8/3R4/5PPP/6K1 b - - 0 1",
            "The rook on d3 has no defender. If it were your rook, you would lose it.", "b5d3")),
        5,
    ),
    Lesson(
        LessonId.ANSWER_THREATS, Area.TACTICS, "What does their move threaten?",
        "After each opponent move, ask what it attacks before you move.",
        "Most of your lost pieces are lost to a threat that the last move created. " +
            "If you ask what it threatens every time, you will see the capture, the fork or the mate before it lands.",
        listOf(
            "Look at the square the piece moved to and the squares it now attacks.",
            "Ask: if I pass, what would they take or threaten?",
            "Look for what the move uncovered, such as a bishop's line opening behind it.",
            "Then pick the move that answers the threat and still helps your plan.",
        ),
        listOf(
            "Continuing your own plan without looking at their move.",
            "Seeing the attacked piece but not the second threat behind it.",
            "Defending a piece with another that is itself attacked.",
        ),
        "In positions where the opponent's last move threatened something, we look at whether your move was a Mistake, Miss or Blunder " +
            "that ignored it. It is a heuristic and can be wrong about pins and discovered checks.",
        listOf(LichessTheme("defensiveMove", "Defensive move puzzles"), YourExamples),
        listOf(Example("r1bqkbnr/pppp1ppp/2n5/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 3 3",
            "White threatens Qxf7 mate. Find a move that deals with it.", "g8f6")),
        5,
    ),
    Lesson(
        LessonId.TAKE_CHANCES, Area.TACTICS, "Punish their mistakes",
        "When the opponent errs, look for the capture, check or fork first.",
        "At your level every game has chances handed to you. A move that follows an opponent's mistake is your best chance to swing the game, " +
            "so it is worth the longest think.",
        listOf(
            "When the opponent's move looks odd or strange, stop and ask what it allowed.",
            "List your checks, captures and threats, in that order.",
            "Look for forks, pins and a piece that is loose or defended once.",
            "Calculate the reply before you play. Take the win, but check it isn't a trap.",
        ),
        listOf(
            "Playing the move you planned before their blunder.",
            "Taking a pawn when a piece was available.",
            "Not looking because the opponent is higher rated.",
        ),
        "Each time your opponent made a Mistake or Blunder, we check your next move. If it was not a flaw, you took the chance. " +
            "If it was a Miss, or a mistake that missed a tactic, it counts against you.",
        listOf(FORKS, LichessTheme("pin", "Pin puzzles"), YourExamples),
        listOf(Example("r3k3/8/8/1N6/8/8/8/4K3 w - - 0 1",
            "Look for a move that attacks two pieces at once.", "b5c7")),
        3,
    ),
    Lesson(
        LessonId.CLOCK_RESERVE, Area.TACTICS, "Keep 10% of your clock",
        "Don't let your clock fall below a tenth of your starting time.",
        "Low on time you play fast, miss things and sometimes lose on the clock. " +
            "Players who keep a reserve keep their thinking for the moves that matter.",
        listOf(
            "Know your time control. For 10 minutes, 1 minute is the line.",
            "Play the opening you know quickly so you save time for the middlegame.",
            "In simple positions with an obvious move, play it.",
            "When you are under the line, simplify and play safe moves instead of clever ones.",
        ),
        listOf(
            "Spending minutes early on a move that did not need it.",
            "Playing to a won position and then running out of time.",
            "Panicking and moving instantly when low, which gives the opponent free tactics.",
        ),
        "We look at your clock before each move. If it fell below 10% of the starting time, we point out the move " +
            "and any mistakes that came after. Losing on time counts against you. It does not apply to daily games, " +
            "games without clock times, or games under 10 moves (unless you lost on time).",
        listOf(YourExamples), emptyList(), 5,
    ),
)

fun lesson(id: LessonId): Lesson = LESSONS.first { it.id == id }
