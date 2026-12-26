package io.github.saravanaa2411.kuttyknight.core.chess

/**
 * Reads PGN text into raw games. It accepts a byte order mark, Windows and old Mac line ends,
 * comments, clock comments, NAGs, variations, missing tags, several games in one text, and a
 * game that starts from a FEN position.
 *
 * The raw moves are the tokens as written; [PgnImport] validates them on a board.
 */
internal object PgnReader {

    private val headerLine = Regex("""^\[\s*([A-Za-z0-9_]+)\s+"((?:[^"\\]|\\.)*)"\s*]\s*$""")
    private val moveNumber = Regex("""\d+\.(\.\.)?""")
    private val nagNumber = Regex("""\$\d+""")
    private val spaces = Regex("""\s+""")
    private val ellipsis = Regex("""\.+""")
    private val annotation = Regex("""^[!?]+$""")
    val resultTokens: Set<String> = setOf("1-0", "0-1", "1/2-1/2", "*")

    /** One raw game: its tags, its SAN tokens and the result token of its movetext, if any. */
    data class RawGame(
        val headers: Map<String, String>,
        val moves: List<String>,
        val result: String?,
    )

    /** Splits PGN text into its games. A text with no game at all gives an empty list. */
    fun parseGames(text: String): List<RawGame> {
        val clean = normalize(text)
        if (clean.isBlank()) return emptyList()

        val chunks = mutableListOf<Pair<Map<String, String>, String>>()
        var headers = LinkedHashMap<String, String>()
        var body = StringBuilder()
        fun flush() {
            if (headers.isNotEmpty() || body.isNotBlank()) {
                chunks += headers to body.toString()
            }
            headers = LinkedHashMap()
            body = StringBuilder()
        }
        for (rawLine in clean.split('\n')) {
            val line = rawLine.trim()
            val match = headerLine.matchEntire(line)
            if (match != null) {
                // A tag line after the movetext starts the next game of the file.
                if (tokensOf(body.toString()).isNotEmpty()) flush()
                headers[unescape(match.groupValues[1])] = unescape(match.groupValues[2])
            } else if (line.isNotEmpty()) {
                body.append(line).append('\n')
            }
        }
        flush()

        val games = mutableListOf<RawGame>()
        for ((chunkHeaders, chunkBody) in chunks) {
            val tokens = tokensOf(chunkBody)
            if (tokens.isEmpty()) {
                if (chunkHeaders.isNotEmpty()) {
                    games += RawGame(chunkHeaders, emptyList(), resultOfHeaders(chunkHeaders))
                }
                continue
            }
            var current = mutableListOf<String>()
            var currentHeaders: Map<String, String> = chunkHeaders
            for (token in tokens) {
                if (token in resultTokens) {
                    // A result token closes the game. A headerless file can hold several games.
                    games += RawGame(currentHeaders, current.toList(), token)
                    current = mutableListOf()
                    currentHeaders = emptyMap()
                } else {
                    current += token
                }
            }
            if (current.isNotEmpty()) {
                games += RawGame(currentHeaders, current.toList(), resultOfHeaders(currentHeaders))
            }
        }
        return games
    }

    /** Removes the BOM and turns every line end into `\n`. */
    private fun normalize(text: String): String =
        text.replace("\uFEFF", "").replace("\r\n", "\n").replace('\r', '\n')

    private fun resultOfHeaders(headers: Map<String, String>): String? =
        headers["Result"]?.trim()?.takeIf { it in resultTokens }

    private fun unescape(text: String): String {
        val out = StringBuilder(text.length)
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char == '\\' && index + 1 < text.length) {
                val next = text[index + 1]
                if (next == '"' || next == '\\') {
                    out.append(next)
                    index += 2
                    continue
                }
            }
            out.append(char)
            index++
        }
        return out.toString()
    }

    /** Splits the movetext into move tokens, without comments, variations, numbers or NAGs. */
    private fun tokensOf(body: String): List<String> {
        val stripped = stripComments(body)
        val cleaned = nagNumber.replace(moveNumber.replace(stripped, " "), " ")
        return spaces.split(cleaned).mapNotNull { raw ->
            val token = raw.trim()
            if (token.isEmpty()) return@mapNotNull null
            if (token in resultTokens) return@mapNotNull token
            if (annotation.matches(token) || ellipsis.matches(token)) return@mapNotNull null
            // Unicode annotation signs (for example ± or ∞) are not moves.
            val ascii = token.filter { it.code < 128 }
            if (ascii.isEmpty()) return@mapNotNull null
            if (annotation.matches(ascii) || ellipsis.matches(ascii)) return@mapNotNull null
            ascii
        }
    }

    /** Removes `{comments}`, `(variations)` and `; line comments`. */
    private fun stripComments(text: String): String {
        val out = StringBuilder(text.length)
        var braces = 0
        var parens = 0
        var lineComment = false
        for (char in text) {
            if (char == '\n') lineComment = false
            when {
                lineComment -> Unit
                char == '{' -> braces++
                char == '}' -> if (braces > 0) braces--
                char == '(' -> if (braces == 0) parens++
                char == ')' -> if (parens > 0) parens--
                char == ';' -> lineComment = true
                braces > 0 || parens > 0 -> Unit
                else -> out.append(char)
            }
        }
        return out.toString()
    }
}
