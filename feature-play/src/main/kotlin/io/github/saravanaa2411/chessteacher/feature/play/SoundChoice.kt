package io.github.saravanaa2411.chessteacher.feature.play

import io.github.saravanaa2411.chessteacher.core.chess.GameResult
import io.github.saravanaa2411.chessteacher.core.chess.Move

/** The short sounds of a game. */
enum class SoundEvent { MOVE, CAPTURE, CHECK, CASTLE, PROMOTION, GAME_OVER }

/**
 * Picks the one sound of a move. The strongest event wins:
 * the end of the game, then check, then castling, then promotion, then capture, then a move.
 *
 * [san] is the notation of the move, for example `Nf3`, `exd5+` or `O-O`. [result] is the
 * state of the game after the move, so a mate or a stalemate gives the game over sound.
 */
fun soundFor(move: Move, san: String, result: GameResult): SoundEvent = when {
    result.isOver -> SoundEvent.GAME_OVER
    san.endsWith("+") || san.endsWith("#") -> SoundEvent.CHECK
    san.startsWith("O-O") -> SoundEvent.CASTLE
    move.promotion != null || san.contains('=') -> SoundEvent.PROMOTION
    san.contains('x') -> SoundEvent.CAPTURE
    else -> SoundEvent.MOVE
}
