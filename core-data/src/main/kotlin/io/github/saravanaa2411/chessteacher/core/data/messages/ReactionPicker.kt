package io.github.saravanaa2411.chessteacher.core.data.messages

import kotlin.random.Random

/** Picks one reaction line without showing the same line twice in a row. Pure Kotlin. */
object ReactionPicker {

    /**
     * Returns one of [variants], different from [lastShown] when another line exists.
     * Returns null for an empty list. The caller passes a seeded [rng] for tests.
     */
    fun pick(variants: List<String>, rng: Random, lastShown: String?): String? {
        if (variants.isEmpty()) return null
        val fresh = if (lastShown == null) variants else variants.filter { it != lastShown }
        val pool = if (fresh.isEmpty()) variants else fresh
        return pool[rng.nextInt(pool.size)]
    }
}
