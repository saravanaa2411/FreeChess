package io.github.saravanaa2411.chessteacher.core.chess

import com.github.bhlangonijr.chesslib.Piece as LibPiece
import com.github.bhlangonijr.chesslib.PieceType as LibPieceType
import com.github.bhlangonijr.chesslib.Side as LibSide
import com.github.bhlangonijr.chesslib.Square as LibSquare
import com.github.bhlangonijr.chesslib.move.Move as LibMove

// This file is the only place where chesslib types are translated to our types.

internal fun Square.toLib(): LibSquare = LibSquare.valueOf(name.uppercase())

internal fun LibSquare.toModel(): Square = Square(file.ordinal, rank.ordinal)

internal fun Color.toLib(): LibSide = if (this == Color.WHITE) LibSide.WHITE else LibSide.BLACK

internal fun LibSide.toModel(): Color = if (this == LibSide.WHITE) Color.WHITE else Color.BLACK

internal fun PieceType.toLib(): LibPieceType = LibPieceType.valueOf(name)

internal fun LibPieceType.toModel(): PieceType = PieceType.valueOf(name)

internal fun LibMove.toModel(): Move = Move(
    from = from.toModel(),
    to = to.toModel(),
    promotion = promotion.takeIf { it != LibPiece.NONE }?.pieceType?.toModel(),
)
