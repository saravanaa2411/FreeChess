package io.github.saravanaa2411.chessteacher.core.data.review

/**
 * A stored engine score from White's point of view.
 *
 * [isMate] true means a forced mate in [value] moves (negative: White gets mated).
 * Otherwise [value] is centipawns. The database stores it as plain text, for example
 * "cp 35" or "mate 3".
 */
data class ReviewScore(val isMate: Boolean, val value: Int) {

    /** The text stored in the database. */
    fun toStored(): String = if (isMate) "$MATE_PREFIX $value" else "$CP_PREFIX $value"

    companion object {
        private const val CP_PREFIX = "cp"
        private const val MATE_PREFIX = "mate"

        /** Reads a stored score. Returns null for null or text we did not write. */
        fun parse(text: String?): ReviewScore? {
            val parts = text?.trim()?.split(' ') ?: return null
            if (parts.size != 2) return null
            val value = parts[1].toIntOrNull() ?: return null
            return when (parts[0]) {
                CP_PREFIX -> ReviewScore(isMate = false, value = value)
                MATE_PREFIX -> ReviewScore(isMate = true, value = value)
                else -> null
            }
        }
    }
}
