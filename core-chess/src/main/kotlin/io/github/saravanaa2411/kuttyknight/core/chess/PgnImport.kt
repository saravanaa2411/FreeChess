package io.github.saravanaa2411.kuttyknight.core.chess

/** What is wrong with the text when no game can be read from it. */
sealed interface PgnReadError {
    /** The text holds no PGN game. */
    data object NotPgn : PgnReadError

    /** The FEN tag of a game is not a position we can play. */
    data object BadFen : PgnReadError

    /**
     * A move is not legal in the position before it, or is not a move we can read.
     * [moveNumber] and [black] say where in the game it is, for example 2... for Black.
     */
    data class IllegalMove(val move: String, val moveNumber: Int, val black: Boolean) : PgnReadError
}

/** The short facts of one game, enough for a list the user can pick from. */
data class PgnGameSummary(
    val white: String?,
    val black: String?,
    val date: String?,
    val result: String,
)

/** One game of a PGN file: either ready to save, or with the reason it cannot be read. */
sealed interface PgnGameEntry {
    val summary: PgnGameSummary

    /** A game that is fully read and can be stored. */
    data class Valid(
        override val summary: PgnGameSummary,
        val headers: Map<String, String>,
        val startFen: String?,
        val result: String,
        /** Clean PGN text: the original tags, plain movetext, no comments. */
        val pgn: String,
        /** The FEN of the position after the last move. */
        val finalFen: String,
        val moveCount: Int,
    ) : PgnGameEntry

    /** A game with a bad start position or a bad move. */
    data class Invalid(
        override val summary: PgnGameSummary,
        val error: PgnReadError,
    ) : PgnGameEntry
}

/** The result of reading PGN text. */
sealed interface PgnImportResult {
    /** One or more games, in file order. Each may be valid or have its own error. */
    data class Games(val games: List<PgnGameEntry>) : PgnImportResult

    /** The text holds no PGN game at all. */
    data class Unreadable(val error: PgnReadError) : PgnImportResult
}

/**
 * Reads PGN text from files or from the clipboard. It accepts comments, clock comments, NAGs,
 * variations, a byte order mark, Windows line ends, missing tags and SetUp/FEN games.
 *
 * Nothing here throws on bad text: a bad game comes back with the first illegal or unreadable
 * move, so the caller can show its name.
 */
object PgnImport {

    /** Files larger than this are refused: 1 MB. */
    const val MAX_BYTES: Int = 1024 * 1024

    /** Reads every game of [text]. */
    fun parse(text: String): PgnImportResult {
        val raw = PgnReader.parseGames(text)
        if (raw.isEmpty()) return PgnImportResult.Unreadable(PgnReadError.NotPgn)
        val entries = raw.map(::validate)
        if (entries.isEmpty()) return PgnImportResult.Unreadable(PgnReadError.NotPgn)
        return PgnImportResult.Games(entries)
    }

    /** Reads text from file bytes. [bytes] must already be checked against [MAX_BYTES]. */
    fun parseBytes(bytes: ByteArray): PgnImportResult =
        parse(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))

    /** True when a mover is valid: both kings are on the board. */
    fun isValidFen(fen: String): Boolean = GameState.fromFen(fen) != null

    private fun validate(raw: PgnReader.RawGame): PgnGameEntry {
        val result = raw.result ?: raw.headers["Result"]?.trim()?.takeIf { it in PgnReader.resultTokens } ?: "*"
        val summary = summaryOf(raw.headers, result)
        val fen = raw.headers["FEN"]?.trim()?.takeIf { it.isNotEmpty() }
        val state = if (fen != null) {
            GameState.fromFen(fen) ?: return PgnGameEntry.Invalid(summary, PgnReadError.BadFen)
        } else {
            GameState.startPosition()
        }
        for (token in raw.moves) {
            val moveNumber = state.moveNumber
            val black = state.sideToMove == Color.BLACK
            val played = state.makeMoveSan(token)
            if (played !is MoveResult.Played) {
                return PgnGameEntry.Invalid(summary, PgnReadError.IllegalMove(token, moveNumber, black))
            }
        }
        val headers = LinkedHashMap(raw.headers)
        headers["Result"] = result
        val pgn = state.toPgn(headers, result)
        return PgnGameEntry.Valid(
            summary = summary,
            headers = raw.headers,
            startFen = fen,
            result = result,
            pgn = pgn,
            finalFen = state.toFen(),
            moveCount = state.moveHistory.size,
        )
    }

    private fun summaryOf(headers: Map<String, String>, result: String): PgnGameSummary =
        PgnGameSummary(
            white = headers["White"]?.trim()?.takeIf { it.isNotEmpty() && it != "?" },
            black = headers["Black"]?.trim()?.takeIf { it.isNotEmpty() && it != "?" },
            date = headers["Date"]?.trim()?.takeIf { it.isNotEmpty() && it != "????.??.??" },
            result = result,
        )
}
