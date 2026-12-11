package io.github.saravanaa2411.chessteacher.core.chess

/** Read one PGN game: the headers, the optional start FEN, and the move tokens in SAN. */
internal object PgnReader {

    private val headerLine = Regex("""^\[(\w+)\s+"(.*)"]$""")
    private val moveNumber = Regex("""\d+\.(\.\.)?""")
    private val resultTokens = setOf("1-0", "0-1", "1/2-1/2", "*")

    data class ParsedPgn(
        val headers: Map<String, String>,
        val startFen: String?,
        val moves: List<String>,
    )

    fun parse(text: String): ParsedPgn {
        val headers = LinkedHashMap<String, String>()
        val body = StringBuilder()

        for (line in text.lines()) {
            val match = headerLine.matchEntire(line.trim())
            if (match != null) {
                headers[match.groupValues[1]] = match.groupValues[2]
            } else {
                body.append(line).append(' ')
            }
        }

        val moves = stripComments(body.toString())
            .replace(moveNumber, " ")
            .split(Regex("""\s+"""))
            .filter { it.isNotEmpty() }
            .filterNot { it.startsWith("$") }
            .filterNot { it in resultTokens }

        return ParsedPgn(headers, headers["FEN"], moves)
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
