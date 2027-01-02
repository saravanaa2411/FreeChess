package io.github.saravanaa2411.kuttyknight.feature.play

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saravanaa2411.kuttyknight.ui.theme.AvatarPalette
import io.github.saravanaa2411.kuttyknight.ui.theme.LocalKuttyColors

/** The simple vector shape of one bot avatar. All shapes are original and drawn in code. */
enum class BotAvatarShape {
    BIRD,
    LONG_EARS,
    ROUND_EARS,
    POINTY_EARS,
    SHELL,
    FROG,
    BEE,
    WINGS,
    FIN,
    HORN,
    MANE,
    ROBOT,
}

/** The color and shape of one avatar key. */
data class BotAvatarSpec(val color: Long, val shape: BotAvatarShape)

/**
 * The avatar table that feature-play draws. A test checks it covers every key of
 * [io.github.saravanaa2411.kuttyknight.core.data.bot.BotAvatars] and that no key is extra.
 * No image files and no art from another source are used.
 */
object BotAvatarSpecs {
    private val SPECS: Map<String, BotAvatarSpec> = mapOf(
        "chick" to BotAvatarSpec(AvatarPalette.baseColor("chick"), BotAvatarShape.BIRD),
        "bunny" to BotAvatarSpec(AvatarPalette.baseColor("bunny"), BotAvatarShape.LONG_EARS),
        "dog" to BotAvatarSpec(AvatarPalette.baseColor("dog"), BotAvatarShape.ROUND_EARS),
        "fox" to BotAvatarSpec(AvatarPalette.baseColor("fox"), BotAvatarShape.POINTY_EARS),
        "turtle" to BotAvatarSpec(AvatarPalette.baseColor("turtle"), BotAvatarShape.SHELL),
        "owl" to BotAvatarSpec(AvatarPalette.baseColor("owl"), BotAvatarShape.BIRD),
        "bear" to BotAvatarSpec(AvatarPalette.baseColor("bear"), BotAvatarShape.ROUND_EARS),
        "frog" to BotAvatarSpec(AvatarPalette.baseColor("frog"), BotAvatarShape.FROG),
        "panda" to BotAvatarSpec(AvatarPalette.baseColor("panda"), BotAvatarShape.ROUND_EARS),
        "bee" to BotAvatarSpec(AvatarPalette.baseColor("bee"), BotAvatarShape.BEE),
        "tiger" to BotAvatarSpec(AvatarPalette.baseColor("tiger"), BotAvatarShape.POINTY_EARS),
        "butterfly" to BotAvatarSpec(AvatarPalette.baseColor("butterfly"), BotAvatarShape.WINGS),
        "wolf" to BotAvatarSpec(AvatarPalette.baseColor("wolf"), BotAvatarShape.POINTY_EARS),
        "swan" to BotAvatarSpec(AvatarPalette.baseColor("swan"), BotAvatarShape.BIRD),
        "dolphin" to BotAvatarSpec(AvatarPalette.baseColor("dolphin"), BotAvatarShape.FIN),
        "eagle" to BotAvatarSpec(AvatarPalette.baseColor("eagle"), BotAvatarShape.BIRD),
        "dragon" to BotAvatarSpec(AvatarPalette.baseColor("dragon"), BotAvatarShape.HORN),
        "unicorn" to BotAvatarSpec(AvatarPalette.baseColor("unicorn"), BotAvatarShape.HORN),
        "lion" to BotAvatarSpec(AvatarPalette.baseColor("lion"), BotAvatarShape.MANE),
        "robot" to BotAvatarSpec(AvatarPalette.baseColor("robot"), BotAvatarShape.ROBOT),
    )

    fun keys(): Set<String> = SPECS.keys

    fun spec(avatar: String): BotAvatarSpec? = SPECS[avatar]
}

/** Draws the avatar of one bot as a simple original vector. Unknown keys draw a plain badge. */
@Composable
fun BotAvatar(
    avatar: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val palette = LocalKuttyColors.current
    val spec = BotAvatarSpecs.spec(avatar) ?: BotAvatarSpec(AvatarPalette.baseColor(avatar), BotAvatarShape.ROUND_EARS)
    Canvas(modifier.size(size).clearAndSetSemantics { }) {
        val w = this.size.width
        val h = this.size.height
        val base = Color(spec.color)
        val ink = palette.avatarInk
        val light = palette.avatarLight
        val cx = w / 2f
        val cy = h * 0.54f

        // Soft round background behind every creature.
        drawCircle(color = base.copy(alpha = 0.35f), radius = w * 0.5f, center = Offset(cx, h / 2f))

        when (spec.shape) {
            BotAvatarShape.BIRD -> {
                drawCircle(base, w * 0.27f, Offset(cx, cy))
                // Beak.
                val beak = Path().apply {
                    moveTo(cx + w * 0.22f, cy - h * 0.02f)
                    lineTo(cx + w * 0.37f, cy + h * 0.05f)
                    lineTo(cx + w * 0.22f, cy + h * 0.10f)
                    close()
                }
                drawPath(beak, palette.avatarBeak)
                // Wing.
                drawOval(
                    color = base.darken(),
                    topLeft = Offset(cx - w * 0.20f, cy - h * 0.02f),
                    size = Size(w * 0.16f, h * 0.24f),
                )
            }

            BotAvatarShape.LONG_EARS -> {
                drawOval(base, Offset(cx - w * 0.15f, cy - h * 0.44f), Size(w * 0.11f, h * 0.34f))
                drawOval(base, Offset(cx + w * 0.04f, cy - h * 0.44f), Size(w * 0.11f, h * 0.34f))
                drawCircle(base, w * 0.25f, Offset(cx, cy))
                drawOval(palette.avatarInnerEar, Offset(cx - w * 0.12f, cy - h * 0.40f), Size(w * 0.05f, h * 0.24f))
                drawOval(palette.avatarInnerEar, Offset(cx + w * 0.07f, cy - h * 0.40f), Size(w * 0.05f, h * 0.24f))
            }

            BotAvatarShape.ROUND_EARS -> {
                drawCircle(base.darken(), w * 0.11f, Offset(cx - w * 0.18f, cy - h * 0.20f))
                drawCircle(base.darken(), w * 0.11f, Offset(cx + w * 0.18f, cy - h * 0.20f))
                drawCircle(base, w * 0.26f, Offset(cx, cy))
                // Panda eye patches.
                if (avatar == "panda") {
                    drawCircle(ink, w * 0.075f, Offset(cx - w * 0.10f, cy - h * 0.02f))
                    drawCircle(ink, w * 0.075f, Offset(cx + w * 0.10f, cy - h * 0.02f))
                }
            }

            BotAvatarShape.POINTY_EARS -> {
                val left = Path().apply {
                    moveTo(cx - w * 0.24f, cy - h * 0.12f)
                    lineTo(cx - w * 0.20f, cy - h * 0.42f)
                    lineTo(cx - w * 0.04f, cy - h * 0.22f)
                    close()
                }
                val right = Path().apply {
                    moveTo(cx + w * 0.24f, cy - h * 0.12f)
                    lineTo(cx + w * 0.20f, cy - h * 0.42f)
                    lineTo(cx + w * 0.04f, cy - h * 0.22f)
                    close()
                }
                drawPath(left, base.darken())
                drawPath(right, base.darken())
                drawCircle(base, w * 0.25f, Offset(cx, cy))
            }

            BotAvatarShape.SHELL -> {
                drawCircle(base, w * 0.27f, Offset(cx, cy))
                drawCircle(base.darken(), w * 0.20f, Offset(cx, cy), style = Stroke(width = w * 0.035f))
                drawCircle(light, w * 0.14f, Offset(cx, cy))
                drawLine(ink, Offset(cx, cy), Offset(cx - w * 0.10f, cy - h * 0.10f), w * 0.025f)
                drawLine(ink, Offset(cx, cy), Offset(cx + w * 0.10f, cy - h * 0.10f), w * 0.025f)
                drawLine(ink, Offset(cx, cy), Offset(cx, cy + h * 0.13f), w * 0.025f)
            }

            BotAvatarShape.FROG -> {
                drawCircle(base, w * 0.25f, Offset(cx, cy + h * 0.03f))
                drawCircle(base, w * 0.10f, Offset(cx - w * 0.17f, cy - h * 0.19f))
                drawCircle(base, w * 0.10f, Offset(cx + w * 0.17f, cy - h * 0.19f))
                drawCircle(light, w * 0.05f, Offset(cx - w * 0.17f, cy - h * 0.19f))
                drawCircle(light, w * 0.05f, Offset(cx + w * 0.17f, cy - h * 0.19f))
            }

            BotAvatarShape.BEE -> {
                drawOval(base, Offset(cx - w * 0.24f, cy - h * 0.20f), Size(w * 0.48f, h * 0.42f))
                drawLine(ink, Offset(cx - w * 0.10f, cy - h * 0.18f), Offset(cx - w * 0.10f, cy + h * 0.20f), w * 0.06f)
                drawLine(ink, Offset(cx + w * 0.08f, cy - h * 0.18f), Offset(cx + w * 0.08f, cy + h * 0.20f), w * 0.06f)
                drawCircle(light, w * 0.13f, Offset(cx - w * 0.22f, cy - h * 0.28f))
                drawCircle(light, w * 0.13f, Offset(cx + w * 0.22f, cy - h * 0.28f))
            }

            BotAvatarShape.WINGS -> {
                drawOval(palette.avatarWing, Offset(cx - w * 0.36f, cy - h * 0.18f), Size(w * 0.32f, h * 0.38f))
                drawOval(palette.avatarWing, Offset(cx + w * 0.04f, cy - h * 0.18f), Size(w * 0.32f, h * 0.38f))
                drawLine(ink, Offset(cx, cy - h * 0.18f), Offset(cx, cy + h * 0.18f), w * 0.035f)
            }

            BotAvatarShape.FIN -> {
                drawOval(base, Offset(cx - w * 0.26f, cy - h * 0.16f), Size(w * 0.52f, h * 0.36f))
                val fin = Path().apply {
                    moveTo(cx - w * 0.04f, cy - h * 0.14f)
                    lineTo(cx + w * 0.04f, cy - h * 0.42f)
                    lineTo(cx + w * 0.14f, cy - h * 0.12f)
                    close()
                }
                drawPath(fin, base.darken())
                drawCircle(light, w * 0.045f, Offset(cx - w * 0.15f, cy - h * 0.02f))
            }

            BotAvatarShape.HORN -> {
                drawCircle(base, w * 0.25f, Offset(cx, cy + h * 0.02f))
                val horn = Path().apply {
                    moveTo(cx - w * 0.07f, cy - h * 0.20f)
                    lineTo(cx, cy - h * 0.44f)
                    lineTo(cx + w * 0.07f, cy - h * 0.20f)
                    close()
                }
                drawPath(horn, palette.avatarHorn)
            }

            BotAvatarShape.MANE -> {
                drawCircle(base.darken(), w * 0.32f, Offset(cx, cy))
                drawCircle(base, w * 0.23f, Offset(cx, cy))
            }

            BotAvatarShape.ROBOT -> {
                drawRoundRect(
                    color = base,
                    topLeft = Offset(cx - w * 0.25f, cy - h * 0.22f),
                    size = Size(w * 0.50f, h * 0.44f),
                    cornerRadius = CornerRadius(w * 0.08f, w * 0.08f),
                )
                drawLine(ink, Offset(cx, cy - h * 0.22f), Offset(cx, cy - h * 0.38f), w * 0.035f)
                drawCircle(palette.avatarLamp, w * 0.055f, Offset(cx, cy - h * 0.40f))
                drawCircle(light, w * 0.055f, Offset(cx - w * 0.11f, cy))
                drawCircle(light, w * 0.055f, Offset(cx + w * 0.11f, cy))
            }
        }

        // Eyes and a small smile for every creature, unless the shape already drew them.
        if (spec.shape !in setOf(BotAvatarShape.FROG, BotAvatarShape.BEE, BotAvatarShape.ROBOT)) {
            drawCircle(ink, w * 0.035f, Offset(cx - w * 0.10f, cy + h * 0.02f))
            drawCircle(ink, w * 0.035f, Offset(cx + w * 0.10f, cy + h * 0.02f))
        }
        if (spec.shape !in setOf(BotAvatarShape.SHELL, BotAvatarShape.WINGS)) {
            drawArc(
                color = ink,
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.10f, cy + h * 0.02f),
                size = Size(w * 0.20f, h * 0.16f),
                style = Stroke(width = w * 0.03f, cap = StrokeCap.Round),
            )
        }
    }
}

private fun Color.darken(): Color = Color(
    red = red * 0.78f,
    green = green * 0.78f,
    blue = blue * 0.78f,
    alpha = alpha,
)
