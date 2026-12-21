package io.github.saravanaa2411.chessteacher.feature.review

/** What the review screen shows. */
data class ReviewUiState(
    val loading: Boolean = false,
    /** True when the game could not be read. */
    val failed: Boolean = false,
    val game: ReviewGame? = null,
)
