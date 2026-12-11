package io.github.saravanaa2411.chessteacher.core.engine.uci

/** One "option name ... type ..." line from the engine. */
data class UciOption(
    val name: String,
    val type: OptionType,
    /** Text after "default", for example "1" or "&lt;empty&gt;". */
    val default: String? = null,
    /** Only for spin options. */
    val min: Int? = null,
    /** Only for spin options. */
    val max: Int? = null,
)

/** The option types the engine uses. A type we do not know becomes [UNKNOWN]. */
enum class OptionType(val uciName: String) {
    SPIN("spin"),
    CHECK("check"),
    STRING("string"),
    BUTTON("button"),
    UNKNOWN(""),
    ;

    companion object {
        fun fromText(text: String): OptionType =
            entries.firstOrNull { it.uciName.equals(text, ignoreCase = true) } ?: UNKNOWN
    }
}
