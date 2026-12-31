package io.github.saravanaa2411.kuttyknight.feature.openings

import io.github.saravanaa2411.kuttyknight.core.data.opening.Opening
import io.github.saravanaa2411.kuttyknight.ui.board.BoardUiState

/** One known opening move from the shown position. */
data class ExplorerMove(
    val uci: String,
    val san: String,
    /** The opening reached by this move. */
    val opening: Opening,
)

/** What the opening explorer screen shows. */
data class OpeningExplorerUiState(
    val loading: Boolean = true,
    /** The opening of the shown position, or null at the start position. */
    val opening: Opening? = null,
    /** Known opening moves from the shown position, sorted by SAN text. */
    val moves: List<ExplorerMove> = emptyList(),
    /** The SAN moves played from the start position to the shown position. */
    val path: List<String> = emptyList(),
    /** The board snapshot, or null while loading. */
    val board: BoardUiState? = null,
    /** True after at least one move from the start position. */
    val canGoBack: Boolean = false,
) {
    /** True at the start position, before any move. */
    val atStart: Boolean get() = path.isEmpty()
}
