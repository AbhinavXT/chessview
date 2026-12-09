# Features

- Import: fetches all games of the chess.com account from the public API. Runs quietly once per app start, and on demand with the sync button or pull-to-refresh; reports how many new games were added. Unchanged months are skipped.
- Games list: cards with result badge, colour, opponent and both ratings, rating change, accuracy, time control and how the game ended; newest first, grouped by month with monthly W/D/L. Filters for time class, result and colour, and opponent search.
- Game review: step through a game with first, previous, next and last buttons; the board shows the current position (oriented to your side) with the last move highlighted, and tapping a move in the list jumps to it. "Analyse game" runs Stockfish on the device, carries on if you leave the screen, shows progress and offers Retry after an error. Once analysed, moves are marked (star best, ?! inaccuracy, ? mistake, ?? blunder), a graph shows White's winning chances (tap or drag to pick a move) and the engine's best line is shown for the current position. Standard chess only. Also players, ratings, accuracy, result, opening; open on chess.com, share PGN.
- Stats: W/D/L overall, by colour and by time control; rating chart per time control with peak and current rating; current and longest streaks; average accuracy; how games are won and lost; best win; most-played opponents.
- Openings: W/D/L per opening family and colour, sorted by games played; tap to list those games.
- Appearance: light and dark "club room" theme, adaptive app icon with themed-icon support.
- Licence: the app is GPL-3 and bundles the unmodified official Stockfish sf_19 (GPL-3) for on-device analysis; source at https://github.com/official-stockfish/Stockfish/tree/sf_19.
