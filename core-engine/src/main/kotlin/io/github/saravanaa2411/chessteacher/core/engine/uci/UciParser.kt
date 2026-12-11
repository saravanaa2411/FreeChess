package io.github.saravanaa2411.chessteacher.core.engine.uci

/**
 * Turns one engine line into a [UciMessage].
 *
 * The parser never throws. A line it cannot read comes back as
 * [UciMessage.Unknown]. Extra spaces and tabs are allowed.
 */
object UciParser {

    private val SPACE = Regex("\\s+")
    private val OPTION_HEAD = Regex("""^option\s+name\s+(.+?)\s+type\s+([A-Za-z]+)(.*)$""")
    private val OPTION_PARAM = Regex("""(?:^|\s)(default|min|max|var)\s""")

    /** The move the engine sends when it has no move. */
    private const val NONE_MOVE = "(none)"

    fun parse(rawLine: String): UciMessage {
        val line = rawLine.trim()
        return try {
            when {
                line.isEmpty() -> UciMessage.Unknown(rawLine)
                line == "uciok" -> UciMessage.UciOk(line)
                line == "readyok" -> UciMessage.ReadyOk(line)
                line == "bestmove" || line.startsWith("bestmove ") -> parseBestMove(line)
                line == "option" || line.startsWith("option ") -> parseOption(line)
                line == "info" || line.startsWith("info ") -> parseInfo(line)
                else -> UciMessage.Unknown(rawLine)
            }
        } catch (e: RuntimeException) {
            // Bad input must never break a search.
            UciMessage.Unknown(rawLine)
        }
    }

    private fun parseBestMove(line: String): UciMessage {
        val tokens = line.split(SPACE)
        val move = tokens.getOrNull(1)?.takeUnless { it == NONE_MOVE }
        val ponder = if (tokens.getOrNull(2) == "ponder") tokens.getOrNull(3) else null
        return UciMessage.BestMove(raw = line, move = move, ponder = ponder)
    }

    private fun parseOption(line: String): UciMessage {
        val match = OPTION_HEAD.find(line) ?: return UciMessage.Unknown(line)
        val params = splitParams(match.groupValues[3])
        val option = UciOption(
            name = match.groupValues[1].trim(),
            type = OptionType.fromText(match.groupValues[2]),
            default = params["default"],
            min = params["min"]?.toIntOrNull(),
            max = params["max"]?.toIntOrNull(),
        )
        return UciMessage.Option(raw = line, option = option)
    }

    /** Reads "default X min 1 max 2" into a map. Values may hold spaces. */
    private fun splitParams(rest: String): Map<String, String> {
        val starts = OPTION_PARAM.findAll(rest).toList()
        val params = LinkedHashMap<String, String>()
        starts.forEachIndexed { index, match ->
            val valueStart = match.range.last + 1
            val valueEnd = starts.getOrNull(index + 1)?.range?.first ?: rest.length
            params[match.groupValues[1]] = rest.substring(valueStart, valueEnd).trim()
        }
        return params
    }

    private fun parseInfo(line: String): UciMessage {
        val tokens = line.split(SPACE)
        val info = UciInfoBuilder()
        var index = 1

        while (index < tokens.size) {
            val key = tokens[index]
            when (key) {
                "depth" -> {
                    info.depth = tokens.intAt(index)
                    index += 2
                }

                "seldepth" -> {
                    info.selDepth = tokens.intAt(index)
                    index += 2
                }

                "multipv" -> {
                    info.multipv = tokens.intAt(index)
                    index += 2
                }

                "score" -> {
                    index = info.readScore(tokens, index)
                }

                "nodes" -> {
                    info.nodes = tokens.valueAt(index)?.toLongOrNull()
                    index += 2
                }

                "nps" -> {
                    info.nps = tokens.valueAt(index)?.toLongOrNull()
                    index += 2
                }

                "hashfull" -> {
                    info.hashFull = tokens.intAt(index)
                    index += 2
                }

                "tbhits" -> {
                    info.tbhits = tokens.valueAt(index)?.toLongOrNull()
                    index += 2
                }

                "time" -> {
                    info.timeMillis = tokens.valueAt(index)?.toLongOrNull()
                    index += 2
                }

                "lowerbound" -> {
                    info.lowerBound = true
                    index += 1
                }

                "upperbound" -> {
                    info.upperBound = true
                    index += 1
                }

                "pv" -> {
                    info.pv = tokens.subList(index + 1, tokens.size).toList()
                    index = tokens.size
                }

                "string" -> {
                    // Free text. Keep the rest of the line exactly as it came.
                    val text = line.substringAfter("string").trim()
                    return UciMessage.InfoString(raw = line, text = text)
                }

                else -> index += 1
            }
        }

        return UciMessage.Info(raw = line, info = info.build())
    }

    private fun List<String>.valueAt(keyIndex: Int): String? = getOrNull(keyIndex + 1)

    private fun List<String>.intAt(keyIndex: Int): Int? = valueAt(keyIndex)?.toIntOrNull()

    private class UciInfoBuilder {
        var depth: Int? = null
        var selDepth: Int? = null
        var multipv: Int? = null
        var score: UciScore? = null
        var lowerBound: Boolean = false
        var upperBound: Boolean = false
        var nodes: Long? = null
        var nps: Long? = null
        var hashFull: Int? = null
        var tbhits: Long? = null
        var timeMillis: Long? = null
        var pv: List<String> = emptyList()

        /** Reads "score cp -12" or "score mate 3". Returns the next token to read. */
        fun readScore(tokens: List<String>, index: Int): Int {
            val kind = tokens.getOrNull(index + 1)
            val value = tokens.getOrNull(index + 2)?.toIntOrNull()
            score = when (kind) {
                "cp" -> value?.let { UciScore.Centipawns(it) }
                "mate" -> value?.let { UciScore.Mate(it) }
                else -> null
            }
            // "score wdl 100 200 300" has three numbers after the kind.
            return index + if (kind == "wdl") 5 else 3
        }

        fun build(): UciInfo = UciInfo(
            depth = depth,
            selDepth = selDepth,
            multipv = multipv,
            score = score,
            lowerBound = lowerBound,
            upperBound = upperBound,
            nodes = nodes,
            nps = nps,
            hashFull = hashFull,
            tbhits = tbhits,
            timeMillis = timeMillis,
            pv = pv,
        )
    }
}
