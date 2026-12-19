package io.github.saravanaa2411.chessteacher.core.data.messages

/**
 * A small JSON reader for the message data file. Pure Kotlin, no Android, no extra library.
 * It reads the standard JSON value types and throws [JsonError] on bad input.
 */
internal object MessageJson {

    class JsonError(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val reader = Reader(text)
        val value = reader.value()
        reader.skipSpace()
        if (!reader.atEnd()) throw JsonError("Unexpected text at position ${reader.pos}")
        return value
    }

    private class Reader(private val text: String) {
        var pos: Int = 0

        fun atEnd(): Boolean = pos >= text.length

        fun skipSpace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun value(): Any? {
            skipSpace()
            if (atEnd()) throw JsonError("Unexpected end of JSON")
            return when (val c = text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                else -> if (c == '-' || c.isDigit()) readNumber()
                else throw JsonError("Unexpected character '$c' at position $pos")
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipSpace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipSpace()
                if (peek() != '"') throw JsonError("Expected a key at position $pos")
                val key = readString()
                skipSpace()
                if (peek() != ':') throw JsonError("Expected ':' at position $pos")
                pos++
                map[key] = value()
                skipSpace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw JsonError("Expected ',' or '}' at position $pos")
                }
            }
        }

        private fun readArray(): List<Any?> {
            pos++
            val list = ArrayList<Any?>()
            skipSpace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                list += value()
                skipSpace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw JsonError("Expected ',' or ']' at position $pos")
                }
            }
        }

        private fun readString(): String {
            pos++
            val out = StringBuilder()
            while (true) {
                if (atEnd()) throw JsonError("Text ends inside a string")
                val c = text[pos++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> out.append(escape())
                    else -> {
                        if (c < ' ') throw JsonError("Control character in a string at position ${pos - 1}")
                        out.append(c)
                    }
                }
            }
        }

        private fun escape(): Char {
            if (atEnd()) throw JsonError("Text ends inside an escape")
            return when (val c = text[pos++]) {
                '"' -> '"'
                '\\' -> '\\'
                '/' -> '/'
                'b' -> '\b'
                'f' -> '\u000C'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                'u' -> {
                    if (pos + 4 > text.length) throw JsonError("Bad unicode escape at position $pos")
                    val hex = text.substring(pos, pos + 4)
                    val code = hex.toIntOrNull(16) ?: throw JsonError("Bad unicode escape: $hex")
                    pos += 4
                    code.toChar()
                }
                else -> throw JsonError("Bad escape '\\$c' at position ${pos - 1}")
            }
        }

        private fun readBoolean(): Boolean {
            return when {
                text.startsWith("true", pos) -> {
                    pos += 4
                    true
                }
                text.startsWith("false", pos) -> {
                    pos += 5
                    false
                }
                else -> throw JsonError("Bad value at position $pos")
            }
        }

        private fun readNull(): Any? {
            if (!text.startsWith("null", pos)) throw JsonError("Bad value at position $pos")
            pos += 4
            return null
        }

        private fun readNumber(): Any {
            val start = pos
            if (peek() == '-') pos++
            while (pos < text.length && text[pos].isDigit()) pos++
            var isWhole = true
            if (peek() == '.') {
                isWhole = false
                pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            if (peek() == 'e' || peek() == 'E') {
                isWhole = false
                pos++
                if (peek() == '+' || peek() == '-') pos++
                while (pos < text.length && text[pos].isDigit()) pos++
            }
            val raw = text.substring(start, pos)
            if (isWhole) raw.toLongOrNull()?.let { return it }
            return raw.toDoubleOrNull() ?: throw JsonError("Bad number '$raw' at position $start")
        }

        private fun peek(): Char? = if (pos < text.length) text[pos] else null
    }
}
