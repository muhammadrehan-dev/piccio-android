package com.piccio.app.ui.games

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.piccio.app.core.games.OfflineChessEngine
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class ChessBoardTheme(
    val label: String,
    val lightSq: Color,
    val darkSq: Color,
    val lastLight: Color,
    val lastDark: Color,
    val selectedSq: Color,
) {
    CLASSIC_GREEN(
        label = "Chess.com Green",
        lightSq = Color(0xFFEEEED2),
        darkSq = Color(0xFF769656),
        lastLight = Color(0xFFF6F669),
        lastDark = Color(0xFFBACA2B),
        selectedSq = Color(0xFFF5F682),
    ),
    PICCIO_BLUE(
        label = "Piccio Ice",
        lightSq = Color(0xFFDEE3E6),
        darkSq = Color(0xFF5D7F9C),
        lastLight = Color(0xFF93C5FD),
        lastDark = Color(0xFF3B82F6),
        selectedSq = Color(0xFF60A5FA),
    ),
    WALNUT(
        label = "Walnut",
        lightSq = Color(0xFFF0D9B5),
        darkSq = Color(0xFFB58863),
        lastLight = Color(0xFFCDD26A),
        lastDark = Color(0xFFAAA23A),
        selectedSq = Color(0xFFE6D46C),
    );

    fun next(): ChessBoardTheme = entries[(ordinal + 1) % entries.size]
}

object ChessComPalette {
    val Bg = Color(0xFF161512)          // Chess.com dark slate-charcoal
    val Surface = Color(0xFF21201D)
    val Card = Color(0xFF2A2925)
    val AccentGreen = Color(0xFF81B64C) // Chess.com primary CTA green
    val AccentGreenDark = Color(0xFF5D8A32)
    val Muted = Color(0xFF9E9D99)
    val Border = Color(0x1EFFFFFF)
}

/**
 * Interactive 8x8 Chess.com-style board with vector Staunton pieces, legal move dots/rings,
 * red radial check indicator, Coach hint arrow, and move quality corner badge.
 */
@Composable
fun ChessComBoard(
    position: OfflineChessEngine.ChessPosition,
    flipBoard: Boolean,
    theme: ChessBoardTheme,
    selectedSq: Int?,
    legalTargets: Set<Int>,
    lastMoveFrom: Int?,
    lastMoveTo: Int?,
    hintArrow: Pair<Int, Int>? = null,
    moveQualityBadge: Pair<Int, OfflineChessEngine.MoveQuality>? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onSquareTap: (Int) -> Unit,
) {
    val whiteKingInCheckSq = remember(position) {
        if (OfflineChessEngine.isInCheck(position, true)) OfflineChessEngine.findKing(position.board, true) else -1
    }
    val blackKingInCheckSq = remember(position) {
        if (OfflineChessEngine.isInCheck(position, false)) OfflineChessEngine.findKing(position.board, false) else -1
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            for (visualRow in 0 until 8) {
                val rankIdx = if (flipBoard) 7 - visualRow else visualRow
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    for (visualCol in 0 until 8) {
                        val fileIdx = if (flipBoard) 7 - visualCol else visualCol
                        val sq = rankIdx * 8 + fileIdx
                        val piece = position.board[sq]
                        val isLight = (rankIdx + fileIdx) % 2 == 0
                        val isSelected = selectedSq == sq
                        val isLast = sq == lastMoveFrom || sq == lastMoveTo
                        val isLegalTarget = sq in legalTargets
                        val isCheckedKing = sq == whiteKingInCheckSq || sq == blackKingInCheckSq

                        val bg = when {
                            isSelected -> theme.selectedSq
                            isLast -> if (isLight) theme.lastLight else theme.lastDark
                            isLight -> theme.lightSq
                            else -> theme.darkSq
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(bg)
                                .clickable(enabled = enabled) { onSquareTap(sq) },
                            contentAlignment = Alignment.Center,
                        ) {
                            // Red radial check glow under a checked King
                            if (isCheckedKing) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xEEFF2D2D),
                                                Color(0x88E11D48),
                                                Color.Transparent,
                                            ),
                                            center = center,
                                            radius = size.minDimension * 0.62f,
                                        ),
                                    )
                                }
                            }

                            // Chess.com Legal Move Indicator (center dot for empty, outer ring for capture)
                            if (isLegalTarget) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val dotColor = Color.Black.copy(alpha = 0.22f)
                                    if (piece == '.') {
                                        drawCircle(
                                            color = dotColor,
                                            radius = size.minDimension * 0.165f,
                                            center = center,
                                        )
                                    } else {
                                        val sw = size.minDimension * 0.095f
                                        drawCircle(
                                            color = dotColor,
                                            radius = size.minDimension * 0.44f,
                                            center = center,
                                            style = Stroke(width = sw),
                                        )
                                    }
                                }
                            }

                            // Crisp Staunton Vector Chess Piece
                            if (piece != '.') {
                                ChessPieceVector(
                                    piece = piece,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(2.dp),
                                )
                            }

                            // Rank number on left edge
                            if (visualCol == 0) {
                                Text(
                                    text = "${8 - rankIdx}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLight) theme.darkSq else theme.lightSq,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(start = 2.dp, top = 1.dp),
                                )
                            }
                            // File letter on bottom edge
                            if (visualRow == 7) {
                                Text(
                                    text = "${'a' + fileIdx}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLight) theme.darkSq else theme.lightSq,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 2.dp, bottom = 0.5.dp),
                                )
                            }

                            // Chess.com Move Quality Corner Badge (! / ✓ / ?! / ?? / B)
                            if (moveQualityBadge != null && moveQualityBadge.first == sq &&
                                moveQualityBadge.second != OfflineChessEngine.MoveQuality.NONE
                            ) {
                                val q = moveQualityBadge.second
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(1.5.dp)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(Color(q.colorHex))
                                        .border(1.dp, Color.White, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = q.badge,
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 9.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Coach Hint Arrow Overlay (Chess.com translucent emerald/orange arrow)
        if (hintArrow != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellW = size.width / 8f
                val cellH = size.height / 8f

                fun centerOf(sq: Int): Offset {
                    val r = sq / 8
                    val c = sq % 8
                    val vr = if (flipBoard) 7 - r else r
                    val vc = if (flipBoard) 7 - c else c
                    return Offset((vc + 0.5f) * cellW, (vr + 0.5f) * cellH)
                }

                val start = centerOf(hintArrow.first)
                val end = centerOf(hintArrow.second)
                val dx = end.x - start.x
                val dy = end.y - start.y
                val angle = atan2(dy, dx)
                val headLen = cellW * 0.42f
                val shaftEnd = Offset(
                    end.x - cos(angle) * (headLen * 0.65f),
                    end.y - sin(angle) * (headLen * 0.65f),
                )
                val arrowColor = Color(0xCC22C55E)

                drawLine(
                    color = arrowColor,
                    start = start,
                    end = shaftEnd,
                    strokeWidth = cellW * 0.22f,
                    cap = StrokeCap.Round,
                )

                val p1 = Offset(
                    end.x - headLen * cos(angle - 0.52f),
                    end.y - headLen * sin(angle - 0.52f),
                )
                val p2 = Offset(
                    end.x - headLen * cos(angle + 0.52f),
                    end.y - headLen * sin(angle + 0.52f),
                )
                val head = Path().apply {
                    moveTo(end.x, end.y)
                    lineTo(p1.x, p1.y)
                    lineTo(p2.x, p2.y)
                    close()
                }
                drawPath(head, color = arrowColor, style = Fill)
            }
        }
    }
}

/**
 * Slim vertical Chess.com Evaluation Bar showing live White vs Black advantage.
 */
@Composable
fun ChessEvalBar(
    evalCpWhite: Int,
    flipBoard: Boolean,
    modifier: Modifier = Modifier,
) {
    val clamped = evalCpWhite.coerceIn(-900, 900)
    val whiteFractionTarget = ((clamped + 900f) / 1800f).coerceIn(0.06f, 0.94f)
    val whiteFraction by animateFloatAsState(
        targetValue = whiteFractionTarget,
        animationSpec = tween(320),
        label = "chess_eval_bar",
    )
    val topFraction = if (flipBoard) whiteFraction else (1f - whiteFraction)
    val topColor = if (flipBoard) Color(0xFFF3F4F6) else Color(0xFF33312E)
    val bottomColor = if (flipBoard) Color(0xFF33312E) else Color(0xFFF3F4F6)

    Column(
        modifier = modifier
            .width(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(0.6.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(4.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(topFraction.coerceAtLeast(0.01f))
                .background(topColor),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight((1f - topFraction).coerceAtLeast(0.01f))
                .background(bottomColor),
        )
    }
}

/**
 * Minimal, flat single-strip Coach commentary for "Chess vs Bot" mode —
 * zero heavy borders, zero duplicate hint buttons, and taps cleanly into a sheet for "Why?".
 */
@Composable
fun CompactBotCoachStrip(
    coachBadgeColor: Color,
    message: OfflineChessEngine.CoachMessage,
    onTapExplain: (() -> Unit)? = null,
) {
    val quality = message.quality
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ChessComPalette.Surface)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (quality != OfflineChessEngine.MoveQuality.NONE) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(quality.colorHex)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = quality.badge,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(coachBadgeColor),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = message.headline,
                color = Color.White,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = message.detail,
                color = Color(0xFFB8B7B2),
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (onTapExplain != null && !message.whatItMeansBody.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(onClick = onTapExplain)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "Why?",
                    color = Color(0xFF7CEEFF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Chess.com-style Friendly Coach Speech Bubble with expandable "What does that mean?" guide
 * (used in dedicated Learn Chess interactive tutorials).
 */
@Composable
fun ChessCoachBubble(
    coachName: String,
    coachBadgeColor: Color,
    isTutorial: Boolean,
    message: OfflineChessEngine.CoachMessage,
    onTapHint: (() -> Unit)? = null,
    onOpenGlossary: (() -> Unit)? = null,
) {
    var expandedMeaning by remember(message.headline, message.whatItMeansTitle) { mutableStateOf(false) }
    val quality = message.quality

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ChessComPalette.Surface)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(coachBadgeColor.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isTutorial) Icons.Rounded.School else Icons.Rounded.SmartToy,
                contentDescription = coachName,
                tint = coachBadgeColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(9.dp))

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (quality != OfflineChessEngine.MoveQuality.NONE) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(quality.colorHex))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = quality.badge,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                Text(
                    text = message.headline,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(
                text = message.detail,
                color = Color(0xFFD5D4D0),
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )

            Row(
                modifier = Modifier.padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!message.whatItMeansTitle.isNullOrBlank() && !message.whatItMeansBody.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { expandedMeaning = !expandedMeaning }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message.whatItMeansTitle,
                            color = Color(0xFFD5D4D0),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = if (expandedMeaning) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = Color(0xFFD5D4D0),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (onTapHint != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(ChessComPalette.AccentGreen.copy(alpha = 0.20f))
                            .clickable(onClick = onTapHint)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lightbulb,
                            contentDescription = null,
                            tint = ChessComPalette.AccentGreen,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "Show Move",
                            color = ChessComPalette.AccentGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                if (onOpenGlossary != null && message.whatItMeansTitle == null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onOpenGlossary)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Chess Terms",
                            color = Color(0xFFD5D4D0),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expandedMeaning && !message.whatItMeansBody.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(ChessComPalette.Card)
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = message.whatItMeansBody.orEmpty(),
                        color = Color(0xFFE5E5E0),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

/**
 * Minimal Chess.com Player Strip above and below the board (compact single-row, no heavy card box).
 */
@Composable
fun ChessPlayerStrip(
    name: String,
    subtitle: String? = null,
    eloBadge: String? = null,
    avatarBg: Color,
    isActiveTurn: Boolean,
    capturedPieces: List<Char>,
    materialAdvantage: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(avatarBg),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.trim().take(1).uppercase().ifEmpty { "P" },
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!eloBadge.isNullOrBlank()) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = "($eloBadge)",
                color = ChessComPalette.Muted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
        } else if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = subtitle,
                color = ChessComPalette.Muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isActiveTurn) {
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(ChessComPalette.AccentGreen),
            )
        }
        Spacer(Modifier.weight(1f))
        if (capturedPieces.isNotEmpty() || materialAdvantage > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                capturedPieces.take(8).forEach { cp ->
                    ChessPieceVector(piece = cp, modifier = Modifier.size(13.dp))
                }
                if (materialAdvantage > 0) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "+$materialAdvantage",
                        color = ChessComPalette.AccentGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

// =========================================================================
// CRISP VECTOR STAUNTON CHESS PIECES (CHESS.COM NEO STYLE — NO SYSTEM EMOJI)
// =========================================================================

@Composable
fun ChessPieceVector(piece: Char, modifier: Modifier = Modifier) {
    val isWhite = piece.isUpperCase()
    val kind = piece.lowercaseChar()
    val fill = if (isWhite) Color(0xFFFCFCFA) else Color(0xFF282A30)
    val stroke = if (isWhite) Color(0xFF1F2229) else Color(0xFF0E1014)
    val detail = if (isWhite) Color(0xFF1F2229).copy(alpha = 0.72f) else Color(0xFFFFFFFF).copy(alpha = 0.34f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (minOf(w, h) * 0.055f).coerceIn(1.2f, 3.2f)
        val strokeStyle = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val detailStroke = Stroke(width = sw * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (kind) {
            'p' -> drawPawn(w, h, fill, stroke, detail, strokeStyle, detailStroke)
            'r' -> drawRook(w, h, fill, stroke, detail, strokeStyle, detailStroke)
            'n' -> drawKnight(w, h, fill, stroke, detail, strokeStyle, detailStroke)
            'b' -> drawBishop(w, h, fill, stroke, detail, strokeStyle, detailStroke)
            'q' -> drawQueen(w, h, fill, stroke, detail, strokeStyle, detailStroke)
            'k' -> drawKing(w, h, fill, stroke, detail, strokeStyle, detailStroke)
        }
    }
}

private fun DrawScope.drawBasePedestal(
    w: Float,
    h: Float,
    fill: Color,
    stroke: Color,
    detail: Color,
    strokeStyle: Stroke,
    detailStroke: Stroke,
) {
    drawRoundRect(
        color = fill,
        topLeft = Offset(w * 0.18f, h * 0.78f),
        size = Size(w * 0.64f, h * 0.13f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
    )
    drawRoundRect(
        color = stroke,
        topLeft = Offset(w * 0.18f, h * 0.78f),
        size = Size(w * 0.64f, h * 0.13f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        style = strokeStyle,
    )
    drawLine(
        color = detail,
        start = Offset(w * 0.25f, h * 0.845f),
        end = Offset(w * 0.75f, h * 0.845f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawPawn(
    w: Float, h: Float, fill: Color, stroke: Color, detail: Color,
    strokeStyle: Stroke, detailStroke: Stroke,
) {
    val body = Path().apply {
        moveTo(w * 0.34f, h * 0.78f)
        cubicTo(w * 0.36f, h * 0.60f, w * 0.42f, h * 0.50f, w * 0.40f, h * 0.44f)
        lineTo(w * 0.60f, h * 0.44f)
        cubicTo(w * 0.58f, h * 0.50f, w * 0.64f, h * 0.60f, w * 0.66f, h * 0.78f)
        close()
    }
    drawPath(body, fill)
    drawPath(body, stroke, style = strokeStyle)

    // Collar
    drawRoundRect(
        color = fill,
        topLeft = Offset(w * 0.33f, h * 0.41f),
        size = Size(w * 0.34f, h * 0.07f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
    )
    drawRoundRect(
        color = stroke,
        topLeft = Offset(w * 0.33f, h * 0.41f),
        size = Size(w * 0.34f, h * 0.07f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f),
        style = strokeStyle,
    )
    // Head
    drawCircle(color = fill, radius = w * 0.145f, center = Offset(w * 0.50f, h * 0.28f))
    drawCircle(color = stroke, radius = w * 0.145f, center = Offset(w * 0.50f, h * 0.28f), style = strokeStyle)
    drawBasePedestal(w, h, fill, stroke, detail, strokeStyle, detailStroke)
}

private fun DrawScope.drawRook(
    w: Float, h: Float, fill: Color, stroke: Color, detail: Color,
    strokeStyle: Stroke, detailStroke: Stroke,
) {
    val tower = Path().apply {
        moveTo(w * 0.26f, h * 0.78f)
        lineTo(w * 0.31f, h * 0.38f)
        lineTo(w * 0.24f, h * 0.32f)
        lineTo(w * 0.24f, h * 0.16f)
        lineTo(w * 0.36f, h * 0.16f)
        lineTo(w * 0.36f, h * 0.24f)
        lineTo(w * 0.44f, h * 0.24f)
        lineTo(w * 0.44f, h * 0.16f)
        lineTo(w * 0.56f, h * 0.16f)
        lineTo(w * 0.56f, h * 0.24f)
        lineTo(w * 0.64f, h * 0.24f)
        lineTo(w * 0.64f, h * 0.16f)
        lineTo(w * 0.76f, h * 0.16f)
        lineTo(w * 0.76f, h * 0.32f)
        lineTo(w * 0.69f, h * 0.38f)
        lineTo(w * 0.74f, h * 0.78f)
        close()
    }
    drawPath(tower, fill)
    drawPath(tower, stroke, style = strokeStyle)
    drawLine(detail, Offset(w * 0.32f, h * 0.38f), Offset(w * 0.68f, h * 0.38f), strokeWidth = detailStroke.width)
    drawLine(detail, Offset(w * 0.30f, h * 0.68f), Offset(w * 0.70f, h * 0.68f), strokeWidth = detailStroke.width)
    drawBasePedestal(w, h, fill, stroke, detail, strokeStyle, detailStroke)
}

private fun DrawScope.drawKnight(
    w: Float, h: Float, fill: Color, stroke: Color, detail: Color,
    strokeStyle: Stroke, detailStroke: Stroke,
) {
    val horse = Path().apply {
        moveTo(w * 0.26f, h * 0.78f)
        cubicTo(w * 0.26f, h * 0.58f, w * 0.36f, h * 0.52f, w * 0.40f, h * 0.44f)
        lineTo(w * 0.24f, h * 0.48f)
        cubicTo(w * 0.18f, h * 0.46f, w * 0.18f, h * 0.38f, w * 0.23f, h * 0.33f)
        lineTo(w * 0.38f, h * 0.20f)
        lineTo(w * 0.40f, h * 0.12f)
        lineTo(w * 0.50f, h * 0.18f)
        cubicTo(w * 0.68f, h * 0.20f, w * 0.78f, h * 0.38f, w * 0.74f, h * 0.78f)
        close()
    }
    drawPath(horse, fill)
    drawPath(horse, stroke, style = strokeStyle)
    // Eye dot + mane accent
    drawCircle(color = detail, radius = w * 0.032f, center = Offset(w * 0.39f, h * 0.31f))
    drawLine(detail, Offset(w * 0.56f, h * 0.28f), Offset(w * 0.64f, h * 0.68f), strokeWidth = detailStroke.width)
    drawBasePedestal(w, h, fill, stroke, detail, strokeStyle, detailStroke)
}

private fun DrawScope.drawBishop(
    w: Float, h: Float, fill: Color, stroke: Color, detail: Color,
    strokeStyle: Stroke, detailStroke: Stroke,
) {
    val mitre = Path().apply {
        moveTo(w * 0.28f, h * 0.78f)
        cubicTo(w * 0.30f, h * 0.62f, w * 0.36f, h * 0.56f, w * 0.34f, h * 0.46f)
        cubicTo(w * 0.30f, h * 0.32f, w * 0.40f, h * 0.22f, w * 0.50f, h * 0.18f)
        cubicTo(w * 0.60f, h * 0.22f, w * 0.70f, h * 0.32f, w * 0.66f, h * 0.46f)
        cubicTo(w * 0.64f, h * 0.56f, w * 0.70f, h * 0.62f, w * 0.72f, h * 0.78f)
        close()
    }
    drawPath(mitre, fill)
    drawPath(mitre, stroke, style = strokeStyle)
    // Top finial ball
    drawCircle(color = fill, radius = w * 0.06f, center = Offset(w * 0.50f, h * 0.13f))
    drawCircle(color = stroke, radius = w * 0.06f, center = Offset(w * 0.50f, h * 0.13f), style = strokeStyle)
    // Mitre cross/slit
    drawLine(detail, Offset(w * 0.44f, h * 0.38f), Offset(w * 0.58f, h * 0.27f), strokeWidth = detailStroke.width)
    drawLine(detail, Offset(w * 0.35f, h * 0.62f), Offset(w * 0.65f, h * 0.62f), strokeWidth = detailStroke.width)
    drawBasePedestal(w, h, fill, stroke, detail, strokeStyle, detailStroke)
}

private fun DrawScope.drawQueen(
    w: Float, h: Float, fill: Color, stroke: Color, detail: Color,
    strokeStyle: Stroke, detailStroke: Stroke,
) {
    val crown = Path().apply {
        moveTo(w * 0.24f, h * 0.78f)
        lineTo(w * 0.16f, h * 0.29f)
        lineTo(w * 0.34f, h * 0.52f)
        lineTo(w * 0.38f, h * 0.22f)
        lineTo(w * 0.50f, h * 0.48f)
        lineTo(w * 0.62f, h * 0.22f)
        lineTo(w * 0.66f, h * 0.52f)
        lineTo(w * 0.84f, h * 0.29f)
        lineTo(w * 0.76f, h * 0.78f)
        close()
    }
    drawPath(crown, fill)
    drawPath(crown, stroke, style = strokeStyle)
    // 4 Crown pearls
    val pearls = listOf(
        Offset(w * 0.16f, h * 0.25f),
        Offset(w * 0.38f, h * 0.18f),
        Offset(w * 0.62f, h * 0.18f),
        Offset(w * 0.84f, h * 0.25f),
    )
    pearls.forEach { pt ->
        drawCircle(color = fill, radius = w * 0.052f, center = pt)
        drawCircle(color = stroke, radius = w * 0.052f, center = pt, style = strokeStyle)
    }
    drawLine(detail, Offset(w * 0.28f, h * 0.68f), Offset(w * 0.72f, h * 0.68f), strokeWidth = detailStroke.width)
    drawBasePedestal(w, h, fill, stroke, detail, strokeStyle, detailStroke)
}

private fun DrawScope.drawKing(
    w: Float, h: Float, fill: Color, stroke: Color, detail: Color,
    strokeStyle: Stroke, detailStroke: Stroke,
) {
    // Top Cross
    drawLine(stroke, Offset(w * 0.50f, h * 0.09f), Offset(w * 0.50f, h * 0.29f), strokeWidth = strokeStyle.width * 1.45f, cap = StrokeCap.Round)
    drawLine(stroke, Offset(w * 0.40f, h * 0.17f), Offset(w * 0.60f, h * 0.17f), strokeWidth = strokeStyle.width * 1.45f, cap = StrokeCap.Round)
    drawLine(fill, Offset(w * 0.50f, h * 0.11f), Offset(w * 0.50f, h * 0.27f), strokeWidth = strokeStyle.width * 0.65f, cap = StrokeCap.Round)
    drawLine(fill, Offset(w * 0.42f, h * 0.17f), Offset(w * 0.58f, h * 0.17f), strokeWidth = strokeStyle.width * 0.65f, cap = StrokeCap.Round)

    val body = Path().apply {
        moveTo(w * 0.25f, h * 0.78f)
        cubicTo(w * 0.16f, h * 0.50f, w * 0.18f, h * 0.30f, w * 0.38f, h * 0.32f)
        lineTo(w * 0.50f, h * 0.39f)
        lineTo(w * 0.62f, h * 0.32f)
        cubicTo(w * 0.82f, h * 0.30f, w * 0.84f, h * 0.50f, w * 0.75f, h * 0.78f)
        close()
    }
    drawPath(body, fill)
    drawPath(body, stroke, style = strokeStyle)
    drawLine(detail, Offset(w * 0.50f, h * 0.39f), Offset(w * 0.50f, h * 0.66f), strokeWidth = detailStroke.width)
    drawLine(detail, Offset(w * 0.28f, h * 0.67f), Offset(w * 0.72f, h * 0.67f), strokeWidth = detailStroke.width)
    drawBasePedestal(w, h, fill, stroke, detail, strokeStyle, detailStroke)
}
