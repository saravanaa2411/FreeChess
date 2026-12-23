package io.github.saravanaa2411.chessteacher.feature.review

/** The string resource of [label]: friendly words in Kids mode, standard names for adults. */
internal fun moveLabelText(label: MoveLabel, kids: Boolean): Int = if (kids) {
    when (label) {
        MoveLabel.BEST -> R.string.review_label_best_kids
        MoveLabel.GOOD -> R.string.review_label_good_kids
        MoveLabel.INACCURACY -> R.string.review_label_inaccuracy_kids
        MoveLabel.MISTAKE -> R.string.review_label_mistake_kids
        MoveLabel.BLUNDER -> R.string.review_label_blunder_kids
    }
} else {
    when (label) {
        MoveLabel.BEST -> R.string.review_label_best
        MoveLabel.GOOD -> R.string.review_label_good
        MoveLabel.INACCURACY -> R.string.review_label_inaccuracy
        MoveLabel.MISTAKE -> R.string.review_label_mistake
        MoveLabel.BLUNDER -> R.string.review_label_blunder
    }
}
