package com.ni83.commander.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ni83.commander.R
import com.ni83.commander.game.ColorChanges
import com.ni83.commander.game.Permanent

// The table look: card-frame borders in each card's mana colors, gold for legends, Cinzel for
// names and headings (the closest open font to the card titles), EB Garamond for rules text, and
// a felt-like glow behind every screen. Colors still come from the chosen theme.

/** Fonts bundled with the app (SIL Open Font License, see licenses/). */
object MtgFonts {
    /** Titles, headings, life totals, power and toughness. */
    val Cinzel = FontFamily(
        Font(R.font.cinzel_regular, FontWeight.Normal),
        Font(R.font.cinzel_bold, FontWeight.SemiBold),
        Font(R.font.cinzel_bold, FontWeight.Bold),
    )

    /** Card rules text. */
    val Garamond = FontFamily(
        Font(R.font.garamond_regular, FontWeight.Normal),
        Font(R.font.garamond_semibold, FontWeight.SemiBold),
        Font(R.font.garamond_italic, FontWeight.Normal, FontStyle.Italic),
    )
}

/** Material's type scale with Cinzel for display, headline, and title text; body and labels stay plain for small sizes. */
fun mtgTypography(): Typography {
    val base = Typography()
    fun TextStyle.cinzel() = copy(fontFamily = MtgFonts.Cinzel, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
    return base.copy(
        displayLarge = base.displayLarge.cinzel(),
        displayMedium = base.displayMedium.cinzel(),
        displaySmall = base.displaySmall.cinzel(),
        headlineLarge = base.headlineLarge.cinzel(),
        headlineMedium = base.headlineMedium.cinzel(),
        headlineSmall = base.headlineSmall.cinzel(),
        titleLarge = base.titleLarge.cinzel(),
        titleMedium = base.titleMedium.cinzel(),
        titleSmall = base.titleSmall.cinzel(),
    )
}

/** Corners a little tighter than Material's, closer to a card's. */
val MtgShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp),
)

/** A card's rules text, in the card's own kind of serif. */
val cardTextStyle: TextStyle
    @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontFamily = MtgFonts.Garamond, fontSize = 17.sp, lineHeight = 22.sp)

/** The colors of the five mana and the frames that aren't one of them. */
object ManaFrame {
    val White = Color(0xFFF1E6C3)
    val Blue = Color(0xFF4F95DA)
    val Black = Color(0xFF9C8AA8)
    val Red = Color(0xFFE25A40)
    val Green = Color(0xFF4AA864)
    val Gold = Color(0xFFD9B45A)
    val Artifact = Color(0xFFA7B3BF)
    val Land = Color(0xFFB08A5E)
    val Colorless = Color(0xFF9CA2A8)

    private fun of(c: String): Color? = when (c.trim().lowercase()) {
        "w", "white" -> White
        "u", "blue" -> Blue
        "b", "black" -> Black
        "r", "red" -> Red
        "g", "green" -> Green
        else -> null
    }

    /**
     * A card's frame colors: its colors (from Scryfall, else its mana cost), or for a colorless
     * card the land, artifact, or colorless frame. Two or more colors run as a gradient.
     */
    fun of(colors: List<String>, typeLine: String, manaCost: String? = null): List<Color> {
        val fromColors = colors.mapNotNull { of(it) }.distinct()
        val fromCost = if (fromColors.isEmpty()) {
            Regex("""\{([^}]+)\}""").findAll(manaCost.orEmpty()).flatMap { m -> m.groupValues[1].split('/').asSequence() }
                .mapNotNull { of(it) }.distinct().toList()
        } else emptyList()
        val all = fromColors.ifEmpty { fromCost }
        return when {
            all.isNotEmpty() -> all
            typeLine.contains("Land", true) -> listOf(Land)
            typeLine.contains("Artifact", true) -> listOf(Artifact)
            else -> listOf(Colorless)
        }
    }

    /** A permanent's frame in its colors now: [changed] when a card changes them (Painter's Servant), else its own. */
    fun of(p: Permanent, changed: List<String>? = null): List<Color> =
        if (changed != null) of(changed, p.typeLine) else of(p.colors, p.typeLine, p.manaCost)
}

/**
 * A token's name with its own colors ("White and black Spirit"): a white Spirit and a white and
 * black one are different tokens. Colorless noncreature tokens (Treasure) and other cards keep
 * their name.
 */
fun boardName(p: Permanent): String =
    if (!p.isToken || p.copyOf != null || (p.colors.isEmpty() && !p.isCreature)) p.name
    else ColorChanges.words(p.colors).replaceFirstChar { it.uppercase() } + " " + p.name

/** "Now white and black (Painter's Servant)": a permanent whose colors a card changes. */
fun colorChangeNote(changed: ColorChanges.Changed?): String? =
    changed?.let { "Now ${ColorChanges.words(it.colors)} (${it.by.joinToString()})" }

/** The frame as a brush: one color, or the colors across the card. */
fun frameBrush(frame: List<Color>): Brush =
    if (frame.size <= 1) Brush.linearGradient(listOf(frame.firstOrNull() ?: ManaFrame.Colorless, frame.firstOrNull() ?: ManaFrame.Colorless))
    else Brush.linearGradient(frame, start = Offset.Zero, end = Offset.Infinite)

/**
 * A card-like panel: its frame colors as the border (thicker and edged in gold for a legend or
 * commander) and a faint wash of the first color over the surface, darker when tapped.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FramedCard(
    frame: List<Color>,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    legendary: Boolean = false,
    dim: Boolean = false,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable () -> Unit,
) {
    val surface = if (dim) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.surface
    val tint = (frame.firstOrNull() ?: ManaFrame.Colorless)
    val fill = Brush.verticalGradient(
        listOf(
            tint.copy(alpha = if (selected) 0.30f else if (dim) 0.06f else 0.13f).compositeOver(surface),
            surface,
        ),
    )
    val edge = if (legendary) listOf(ManaFrame.Gold) + frame + ManaFrame.Gold else frame
    val clicks = if (onClick != null || onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick, onLongClickLabel = onLongClickLabel)
    } else Modifier
    Box(
        modifier
            .clip(shape)
            .background(fill)
            .border(if (legendary || selected) 2.dp else 1.25.dp, frameBrush(edge.map { it.copy(alpha = if (dim) 0.45f else 0.9f) }), shape)
            .then(clicks),
    ) { content() }
}

/** Power and toughness in the corner box a card has, edged in its frame color. */
@Composable
fun PtBox(text: String, frame: List<Color>, highlight: Boolean = false, size: Int = 22, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f))
            .border(1.5.dp, frameBrush(frame), shape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = size.sp, lineHeight = (size + 4).sp),
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A section heading like a card's type line: small caps with a rule running off to the right. */
@Composable
fun TypeLine(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, letterSpacing = 1.2.sp),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), Color.Transparent))),
        )
        trailing()
    }
}

/** A thin strip in a card's frame colors, for dense lists (a deck's card rows). */
@Composable
fun FrameStrip(frame: List<Color>, height: Dp = 28.dp) {
    Box(Modifier.width(4.dp).height(height).clip(RoundedCornerShape(2.dp)).background(Brush.verticalGradient(if (frame.size > 1) frame else frame + frame)))
    Spacer(Modifier.width(8.dp))
}

/** The table behind every screen: a soft glow of the theme's [primary] at the top over [bg], darker toward the edges. */
fun Modifier.tableBackground(bg: Color, primary: Color): Modifier {
    val light = bg.luminance() > 0.5f
    val glow = primary.copy(alpha = if (light) 0.07f else 0.10f).compositeOver(bg)
    return this
        .background(bg)
        .background(Brush.radialGradient(listOf(glow, bg), center = Offset(540f, 0f), radius = 1800f))
        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = if (light) 0.04f else 0.18f))))
}
