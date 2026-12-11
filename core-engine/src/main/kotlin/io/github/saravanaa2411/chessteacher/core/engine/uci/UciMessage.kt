package io.github.saravanaa2411.chessteacher.core.engine.uci

/**
 * One line from the engine, parsed.
 *
 * Every value is a plain Kotlin type. The parser never throws; a line it does
 * not understand comes back as [Unknown].
 */
sealed interface UciMessage {
    /** The line exactly as the engine printed it, without the line break. */
    val raw: String

    /** "uciok": the engine answered the "uci" command. */
    data class UciOk(override val raw: String) : UciMessage

    /** "readyok": the engine is ready for commands. */
    data class ReadyOk(override val raw: String) : UciMessage

    /** "option name ... type ...": one engine setting. */
    data class Option(override val raw: String, val option: UciOption) : UciMessage

    /** "info ...": one line of search information. */
    data class Info(override val raw: String, val info: UciInfo) : UciMessage

    /** "info string ...": free text from the engine, for example the net name. */
    data class InfoString(override val raw: String, val text: String) : UciMessage

    /** "bestmove ...": the move the engine picked. */
    data class BestMove(
        override val raw: String,
        /** The move, for example "e2e4". Null for "bestmove (none)". */
        val move: String?,
        /** The expected reply, when the engine sends "ponder". */
        val ponder: String?,
    ) : UciMessage

    /** A line this parser does not handle, kept as text. */
    data class Unknown(override val raw: String) : UciMessage
}
