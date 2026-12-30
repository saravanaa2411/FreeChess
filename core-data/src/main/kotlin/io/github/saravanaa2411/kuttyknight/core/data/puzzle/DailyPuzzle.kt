package io.github.saravanaa2411.kuttyknight.core.data.puzzle

import java.util.Calendar
import java.util.TimeZone

/** Where a puzzle attempt comes from. Each mode keeps its own unfinished attempt. */
enum class PuzzleMode(val storageKey: String) {
    NORMAL("normal"),
    THEME("theme"),
    DAILY("daily"),
    ;

    companion object {
        fun fromKey(key: String): PuzzleMode =
            entries.firstOrNull { it.storageKey == key } ?: NORMAL
    }
}

/**
 * The plain theme list. [key] is the stable app key, [lichessTheme] is the theme name in the
 * bundled Lichess puzzle data.
 */
enum class PuzzleTheme(val key: String, val lichessTheme: String) {
    FORK("fork", "fork"),
    PIN("pin", "pin"),
    SKEWER("skewer", "skewer"),
    MATE_IN_1("mateIn1", "mateIn1"),
    MATE_IN_2("mateIn2", "mateIn2"),
    BACK_RANK("backRank", "backRankMate"),
    ENDGAME("endgame", "endgame"),
    ;

    companion object {
        fun fromKey(key: String): PuzzleTheme? = entries.firstOrNull { it.key == key }
    }
}

/** One row of the theme list: the theme and how many of its puzzles the player solved. */
data class PuzzleThemeSummary(
    val theme: PuzzleTheme,
    val solved: Int,
)

/**
 * The daily puzzle is picked from the local date only, so it works offline and is the same
 * puzzle all day. The day number counts local calendar days since 1970-01-01.
 */
object DailyPuzzle {

    const val MILLIS_PER_DAY: Long = 86_400_000L

    /** Local calendar day number for [millis] in [timeZone]. */
    fun dayNumber(millis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = Calendar.getInstance(timeZone)
        calendar.timeInMillis = millis
        val offset = calendar.get(Calendar.ZONE_OFFSET) + calendar.get(Calendar.DST_OFFSET)
        return Math.floorDiv(millis + offset, MILLIS_PER_DAY)
    }

    /** Index of the daily puzzle in a set of [count] puzzles for [day]. */
    fun indexFor(day: Long, count: Int): Int {
        if (count <= 0) return 0
        return Math.floorMod(day, count.toLong()).toInt()
    }
}
