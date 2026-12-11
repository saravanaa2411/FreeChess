package io.github.saravanaa2411.chessteacher.core.chess

/**
 * A square on the board.
 *
 * [file] is 0 for `a` to 7 for `h`. [rank] is 0 for rank 1 to 7 for rank 8.
 */
data class Square(val file: Int, val rank: Int) {

    init {
        require(file in 0..7) { "Bad file: $file" }
        require(rank in 0..7) { "Bad rank: $rank" }
    }

    val name: String get() = "${'a' + file}${rank + 1}"

    val isLight: Boolean get() = (file + rank) % 2 == 1

    override fun toString(): String = name

    companion object {
        /** Returns the square for text such as `e4`, or null when the text is not a square. */
        fun of(name: String): Square? {
            val text = name.trim()
            if (text.length != 2) return null
            val file = text[0].lowercaseChar()
            val rank = text[1]
            if (file !in 'a'..'h' || rank !in '1'..'8') return null
            return Square(file - 'a', rank - '1')
        }
    }
}
