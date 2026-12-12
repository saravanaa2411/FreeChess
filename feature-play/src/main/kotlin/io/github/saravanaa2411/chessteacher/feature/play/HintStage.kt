package io.github.saravanaa2411.chessteacher.feature.play

/** How far the two-step hint is. */
enum class HintStage {
    /** No hint on the board. */
    NONE,

    /** The piece to move is selected. The next Hint tap adds the arrow. */
    PIECE,

    /** The arrow is drawn. */
    ARROW,
}
