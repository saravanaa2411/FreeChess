package io.github.saravanaa2411.kuttyknight.core.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece as LibPiece
import com.github.bhlangonijr.chesslib.PieceType as LibPieceType
import com.github.bhlangonijr.chesslib.Square as LibSquare
import com.github.bhlangonijr.chesslib.move.Move as LibMove

/**
 * One chess game: the position, the rules and the move history.
 *
 * Every method that takes move text answers with a [MoveResult]. An illegal or unknown move
 * never throws an exception.
 */
class GameState private constructor(private val board: Board) {

    private val sans = mutableListOf<String>()
    private val ucis = mutableListOf<String>()
    private var cachedLegalMoves: List<Move>? = null
    /** The FEN of the starting position of this game, for example when it came from a custom FEN. */
    val startFen: String = board.fen
    private var importedHeaders: Map<String, String> = emptyMap()

    val sideToMove: Color get() = board.sideToMove.toModel()

    /** The moves played so far in SAN, for example `e4`, `Nf3`, `O-O`, `Qh4#`. */
    val moveHistory: List<String> get() = sans.toList()

    /** The moves played so far in UCI, for example `e2e4`. */
    val uciHistory: List<String> get() = ucis.toList()

    val isCheck: Boolean get() = board.isKingAttacked()

    /** The headers of the PGN this game was loaded from, when it came from PGN text. */
    val pgnHeaders: Map<String, String> get() = importedHeaders

    /** The full move number of the side to move now, for example 1 before White's first move. */
    val moveNumber: Int
        get() = startFullMoveNumber() +
            (ucis.size + if (startSideToMove() == Color.BLACK) 1 else 0) / 2

    fun toFen(): String = board.fen

    /**
     * The position key for opening lookup: piece placement, side to move, castling rights and
     * the en passant square only when a legal en passant capture is possible. Move numbers and
     * the half-move clock are left out, so transpositions give the same key.
     */
    fun positionKey(): String {
        val parts = board.fen.split(' ')
        val placement = parts.getOrElse(0) { "" }
        val side = parts.getOrElse(1) { "w" }
        val castling = parts.getOrElse(2) { "-" }.ifEmpty { "-" }
        val epField = parts.getOrElse(3) { "-" }
        val enPassant = if (epField != "-" && hasLegalEnPassantCapture(epField)) epField else "-"
        return "$placement $side $castling $enPassant"
    }

    /** True when a legal en passant capture to [epSquare] exists in this position. */
    private fun hasLegalEnPassantCapture(epSquare: String): Boolean {
        val target = Square.of(epSquare) ?: return false
        return legalMoves().any { move ->
            move.to == target && pieceAt(move.from)?.type == PieceType.PAWN
        }
    }

    fun legalMoves(): List<Move> {
        cachedLegalMoves?.let { return it }
        val moves = board.legalMoves().map { it.toModel() }
        cachedLegalMoves = moves
        return moves
    }

    fun legalMovesFrom(square: Square): List<Move> = legalMoves().filter { it.from == square }

    /** The piece on [square], or null when the square is empty. */
    fun pieceAt(square: Square): Piece? {
        val piece = board.getPiece(square.toLib())
        if (piece == LibPiece.NONE) return null
        return Piece(piece.pieceSide.toModel(), piece.pieceType.toModel())
    }

    /** The square of the king of [side], or null when that side has no king. */
    fun kingSquare(side: Color = sideToMove): Square? {
        val square = board.getKingSquare(side.toLib())
        return if (square == LibSquare.NONE) null else square.toModel()
    }

    /** The state of the game: still running, won by a side, or drawn with a reason. */
    val result: GameResult
        get() = when {
            legalMoves().isEmpty() -> if (isCheck) winnerOf(sideToMove.opposite()) else GameResult.Draw(DrawReason.Stalemate)
            isInsufficientMaterial() -> GameResult.Draw(DrawReason.InsufficientMaterial)
            board.halfMoveCounter >= 100 -> GameResult.Draw(DrawReason.FiftyMove)
            board.isRepetition() -> GameResult.Draw(DrawReason.ThreefoldRepetition)
            else -> GameResult.Ongoing
        }

    fun makeMove(move: Move): MoveResult {
        val legal = legalMoves()
        val match = legal.firstOrNull {
            it.from == move.from && it.to == move.to && it.promotion == move.promotion
        } ?: return MoveResult.Illegal("Illegal move ${move.toUci()} in ${board.fen}")
        return play(match, legal)
    }

    /** Plays a move from UCI text such as `e2e4` or `a7a8q`. */
    fun makeMoveUci(uci: String): MoveResult {
        val text = uci.trim().lowercase()
        if (text.length !in 4..5) return MoveResult.Illegal("Bad UCI move: $uci")
        val from = Square.of(text.substring(0, 2)) ?: return MoveResult.Illegal("Bad UCI move: $uci")
        val to = Square.of(text.substring(2, 4)) ?: return MoveResult.Illegal("Bad UCI move: $uci")
        val promotion = if (text.length == 5) {
            PieceType.fromLetter(text[4]) ?: return MoveResult.Illegal("Bad UCI move: $uci")
        } else {
            null
        }
        return makeMove(Move(from, to, promotion))
    }

    /** Plays a move from SAN text such as `Nf3`, `exd5`, `O-O` or `Qh4#`. */
    fun makeMoveSan(san: String): MoveResult {
        val text = normalizeSan(san)
        if (text.isEmpty()) return MoveResult.Illegal("Bad SAN move: $san")
        val legal = legalMoves()
        val libMoves = legal.map { it.toLib() }
        val index = legal.indices.firstOrNull { SanWriter.coreSan(board, libMoves[it], libMoves) == text }
            ?: return MoveResult.Illegal("Illegal SAN move: $san in ${board.fen}")
        return play(legal[index], legal)
    }

    /** Takes back the last move and returns it, or null when there is no move to take back. */
    fun undo(): Move? {
        if (sans.isEmpty()) return null
        val undone = board.undoMove() ?: return null
        sans.removeAt(sans.lastIndex)
        ucis.removeAt(ucis.lastIndex)
        cachedLegalMoves = null
        return undone.toModel()
    }

    /**
     * The game as PGN text. [headers] replace the default header values and the headers the
     * game was loaded with. When [result] is given, it is the Result tag and the last token of
     * the movetext; otherwise the result of the position on the board is used.
     */
    fun toPgn(headers: Map<String, String> = emptyMap(), result: String? = null): String {
        val token = result ?: resultToken()
        val tags = LinkedHashMap<String, String>()
        tags["Event"] = "?"
        tags["Site"] = "?"
        tags["Date"] = "????.??.??"
        tags["Round"] = "?"
        tags["White"] = "?"
        tags["Black"] = "?"
        tags["Result"] = token

        if (startFen != START_FEN) {
            tags["SetUp"] = "1"
            tags["FEN"] = startFen
        }
        for ((key, value) in importedHeaders) {
            if (key != "Result") tags[key] = value
        }
        for ((key, value) in headers) tags[key] = value
        tags["Result"] = token

        val tokens = mutableListOf<String>()
        var number = startFullMoveNumber()
        var whiteToMove = startSideToMove() == Color.WHITE
        for (san in sans) {
            if (whiteToMove) {
                tokens += "$number."
            } else if (tokens.isEmpty()) {
                tokens += "$number..."
            }
            tokens += san
            if (whiteToMove) {
                whiteToMove = false
            } else {
                whiteToMove = true
                number++
            }
        }
        tokens += token

        return PgnWriter.headers(tags) + "\n" + PgnWriter.body(tokens) + "\n"
    }

    private fun play(move: Move, legal: List<Move>): MoveResult {
        val libMove = move.toLib()
        val sanCore = SanWriter.coreSan(board, libMove, legal.map { it.toLib() })
        if (!board.doMove(libMove, false)) {
            return MoveResult.Illegal("The library rejected ${move.toUci()}")
        }
        val san = sanCore + SanWriter.suffix(board)
        sans += san
        ucis += move.toUci()
        cachedLegalMoves = null
        return MoveResult.Played(move, san)
    }

    private fun Move.toLib(): LibMove = LibMove(
        from.toLib(),
        to.toLib(),
        promotion?.let { LibPiece.make(board.sideToMove, it.toLib()) } ?: LibPiece.NONE,
    )

    private fun winnerOf(winner: Color): GameResult =
        if (winner == Color.WHITE) GameResult.WhiteWins else GameResult.BlackWins

    private fun normalizeSan(san: String): String {
        var text = san.trim()
        text = text.replace("0-0-0", "O-O-O").replace("0-0", "O-O")
        text = text.replace("e.p.", "").replace("ep", "")
        text = text.filterNot { it in "+#!?" }
        return text.trim()
    }

    private fun isInsufficientMaterial(): Boolean {
        var minors = 0
        var bishops = 0
        var lightBishops = 0
        var darkBishops = 0
        for (file in 0..7) {
            for (rank in 0..7) {
                val square = Square(file, rank)
                when (board.getPiece(square.toLib()).pieceType) {
                    LibPieceType.PAWN, LibPieceType.ROOK, LibPieceType.QUEEN -> return false
                    LibPieceType.KNIGHT -> minors++
                    LibPieceType.BISHOP -> {
                        minors++
                        bishops++
                        if (square.isLight) lightBishops++ else darkBishops++
                    }
                    else -> Unit
                }
            }
        }
        return when {
            minors == 0 -> true
            minors == 1 -> true
            bishops == 2 && minors == 2 && (lightBishops == 2 || darkBishops == 2) -> true
            else -> false
        }
    }

    private fun resultToken(): String = when (result) {
        GameResult.WhiteWins -> "1-0"
        GameResult.BlackWins -> "0-1"
        is GameResult.Draw -> "1/2-1/2"
        GameResult.Ongoing -> "*"
    }

    private fun startSideToMove(): Color {
        val side = startFen.split(' ').getOrNull(1)
        return if (side == "b") Color.BLACK else Color.WHITE
    }

    private fun startFullMoveNumber(): Int =
        startFen.split(' ').getOrNull(5)?.toIntOrNull() ?: 1

    companion object {
        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        fun startPosition(): GameState = GameState(Board())

        /**
         * Loads a position from FEN text. Returns null when the text is not a valid FEN,
         * for example when the piece rows are wrong or a king is missing.
         */
        fun fromFen(fen: String): GameState? = runCatching {
            val text = fen.trim()
            if (!looksLikeFen(text)) return@runCatching null
            val board = Board()
            board.loadFromFen(text)
            GameState(board)
        }.getOrNull()?.takeIf {
            it.kingSquare(Color.WHITE) != null && it.kingSquare(Color.BLACK) != null
        }

        /** Checks the shape of a FEN: eight ranks of eight squares and the side to move. */
        private fun looksLikeFen(fen: String): Boolean {
            val parts = fen.split(Regex("\\s+"))
            if (parts.size < 4) return false
            val ranks = parts[0].split('/')
            if (ranks.size != 8) return false
            for (rank in ranks) {
                var squares = 0
                for (char in rank) {
                    when {
                        char in '1'..'8' -> squares += char - '0'
                        char in "pnbrqkPNBRQK" -> squares++
                        else -> return false
                    }
                }
                if (squares != 8) return false
            }
            if (parts[1] != "w" && parts[1] != "b") return false
            if (parts[2].any { it !in "KQkq-" }) return false
            if (parts[3] != "-" && !Regex("[a-h][36]").matches(parts[3])) return false
            return true
        }

        /**
         * Loads the first game of PGN text, with all its headers and moves.
         * Returns null when the start FEN is bad or a move cannot be read or played.
         */
        fun fromPgn(pgn: String): GameState? {
            val parsed = PgnReader.parseGames(pgn).firstOrNull() ?: return null
            val fen = parsed.headers["FEN"]?.trim()?.takeIf { it.isNotEmpty() }
            val state = if (fen != null) (fromFen(fen) ?: return null) else startPosition()
            state.importedHeaders = parsed.headers
            for (token in parsed.moves) {
                if (!state.makeMoveSan(token).isPlayed) return null
            }
            return state
        }
    }
}
