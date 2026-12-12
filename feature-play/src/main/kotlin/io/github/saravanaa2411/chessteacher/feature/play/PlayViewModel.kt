package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameState
import io.github.saravanaa2411.chessteacher.core.chess.PieceType
import io.github.saravanaa2411.chessteacher.core.chess.Square
import io.github.saravanaa2411.chessteacher.ui.board.BoardController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Holds the two-human game and turns every board action into a new [PlayUiState].
 *
 * The class has no Android dependencies, so it is easy to test. The screen collects [uiState].
 */
class PlayViewModel(initialGame: GameState = GameState.startPosition()) {

    private val controller = BoardController(initialGame)
    private val _uiState = MutableStateFlow(snapshot())
    val uiState: StateFlow<PlayUiState> = _uiState.asStateFlow()

    fun onSquareTap(square: Square) {
        controller.tap(square)
        refresh()
    }

    fun onDrop(from: Square, to: Square) {
        controller.drop(from, to)
        refresh()
    }

    fun onPromotionChoice(type: PieceType) {
        controller.choosePromotion(type)
        refresh()
    }

    fun onPromotionCancel() {
        controller.cancelPromotion()
        refresh()
    }

    fun newGame() {
        controller.newGame()
        refresh()
    }

    fun undo() {
        controller.undo()
        refresh()
    }

    fun flip() {
        controller.flip()
        refresh()
    }

    private fun refresh() {
        _uiState.value = snapshot()
    }

    private fun snapshot(): PlayUiState = PlayUiState(
        board = controller.uiState(),
        moveHistory = controller.game.moveHistory,
        result = controller.game.result,
        canUndo = controller.canUndo,
    )
}
