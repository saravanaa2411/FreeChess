package io.github.saravanaa2411.chessteacher.core.chess

/** Writes the header block and the move text of a PGN game. */
internal object PgnWriter {

    private const val LINE_WIDTH = 80

    fun headers(tags: Map<String, String>): String =
        tags.entries.joinToString("") { "[${it.key} \"${it.value}\"]\n" }

    /** Joins the tokens into lines of at most [LINE_WIDTH] characters. */
    fun body(tokens: List<String>): String {
        val lines = mutableListOf<String>()
        val line = StringBuilder()
        for (token in tokens) {
            if (line.isNotEmpty() && line.length + 1 + token.length > LINE_WIDTH) {
                lines += line.toString()
                line.clear()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(token)
        }
        if (line.isNotEmpty()) lines += line.toString()
        return lines.joinToString("\n")
    }
}
