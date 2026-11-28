package com.ni83.commander.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ni83.commander.R

/** Mana symbol colors, close to the printed ones. */
private val symbolColors = mapOf(
    "W" to Color(0xFFF8F6D8),
    "U" to Color(0xFFC1D7E9),
    "B" to Color(0xFFBAB1AB),
    "R" to Color(0xFFE49977),
    "G" to Color(0xFFA3C095),
)
private val genericColor = Color(0xFFCAC5C0)
private val symbolRegex = Regex("""\{([^}]{1,5})\}""")

/** What's printed inside a symbol: the number or letter, or a mark for tap, untap, snow, energy, Phyrexian. */
private fun glyph(symbol: String): String = when {
    symbol == "T" -> "\u21B7"
    symbol == "Q" -> "\u21B6"
    symbol == "S" -> "\u2744"
    symbol == "E" -> "\u03DF"
    symbol.endsWith("/P") -> "\u03A6"
    // Hybrid: the two colors are the symbol ({2/W} keeps its 2).
    symbol.contains('/') -> symbol.substringBefore('/').takeIf { it.all(Char::isDigit) }.orEmpty()
    else -> symbol
}

/** The printed symbols (res/drawable-nodpi/mana_*.png), by their text inside the braces, lowercase. */
private val symbolImages: Map<String, Int> = mapOf(
    "0" to R.drawable.mana_0,
    "1" to R.drawable.mana_1,
    "2" to R.drawable.mana_2,
    "3" to R.drawable.mana_3,
    "4" to R.drawable.mana_4,
    "5" to R.drawable.mana_5,
    "6" to R.drawable.mana_6,
    "7" to R.drawable.mana_7,
    "8" to R.drawable.mana_8,
    "9" to R.drawable.mana_9,
    "10" to R.drawable.mana_10,
    "11" to R.drawable.mana_11,
    "12" to R.drawable.mana_12,
    "13" to R.drawable.mana_13,
    "14" to R.drawable.mana_14,
    "15" to R.drawable.mana_15,
    "16" to R.drawable.mana_16,
    "17" to R.drawable.mana_17,
    "18" to R.drawable.mana_18,
    "19" to R.drawable.mana_19,
    "20" to R.drawable.mana_20,
    "x" to R.drawable.mana_x,
    "y" to R.drawable.mana_y,
    "z" to R.drawable.mana_z,
    "w" to R.drawable.mana_w,
    "u" to R.drawable.mana_u,
    "b" to R.drawable.mana_b,
    "r" to R.drawable.mana_r,
    "g" to R.drawable.mana_g,
    "s" to R.drawable.mana_s,
    "wu" to R.drawable.mana_wu,
    "wb" to R.drawable.mana_wb,
    "ub" to R.drawable.mana_ub,
    "ur" to R.drawable.mana_ur,
    "br" to R.drawable.mana_br,
    "bg" to R.drawable.mana_bg,
    "rw" to R.drawable.mana_rw,
    "rg" to R.drawable.mana_rg,
    "gw" to R.drawable.mana_gw,
    "gu" to R.drawable.mana_gu,
    "2w" to R.drawable.mana_2w,
    "2u" to R.drawable.mana_2u,
    "2b" to R.drawable.mana_2b,
    "2r" to R.drawable.mana_2r,
    "2g" to R.drawable.mana_2g,
    "wp" to R.drawable.mana_wp,
    "up" to R.drawable.mana_up,
    "bp" to R.drawable.mana_bp,
    "rp" to R.drawable.mana_rp,
    "gp" to R.drawable.mana_gp,
    "t" to R.drawable.mana_t,
    "q" to R.drawable.mana_q,
    "inf" to R.drawable.mana_inf,
    "half" to R.drawable.mana_half,
)

/** The picture for {W}, {2}, {W/U}, {U/W}, {2/B}, {G/P}, {T}, or null to draw it. */
private fun imageFor(symbol: String): Int? {
    val parts = symbol.lowercase().split('/')
    val key = when (symbol) {
        "\u221E" -> "inf"
        "\u00BD" -> "half"
        else -> if (parts.size == 2) listOf(parts[0] + parts[1], parts[1] + parts[0]).firstOrNull { it in symbolImages } else parts.single()
    }
    return key?.let { symbolImages[it] }
}

/** One mana symbol: {W}, {2}, {X}, {W/U}, {B/P}, {T}. */
@Composable
fun ManaSymbol(symbol: String, size: Dp = 18.dp) {
    val s = symbol.uppercase().trim('{', '}')
    // The printed symbol when there is one; drawn otherwise ({C}, {E}, three-part hybrids).
    imageFor(s)?.let { id ->
        Image(painterResource(id), contentDescription = "{$s}", modifier = Modifier.size(size))
        return
    }
    val parts = s.split('/')
    val colors = parts.map { symbolColors[it] ?: genericColor }
    val background = when {
        parts.size == 2 && parts[1] != "P" -> Brush.linearGradient(0.5f to colors[0], 0.5f to colors[1])
        else -> Brush.linearGradient(listOf(colors[0], colors[0]))
    }
    val mark = glyph(s)
    Box(
        Modifier.size(size).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (mark.isNotEmpty()) {
            // A line exactly the glyph's height, trimmed top and bottom, so it sits in the middle of the circle.
            val fontSize = (size.value * if (mark.length > 1) 0.5f else 0.62f).sp
            Text(
                mark,
                color = Color(0xFF1B1A17),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TextStyle(
                    fontSize = fontSize,
                    lineHeight = fontSize,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                ),
            )
        }
    }
}

/** A mana cost as symbols: "{2}{W}{B}". Nothing for an empty cost. */
@Composable
fun ManaCost(cost: String?, size: Dp = 18.dp, modifier: Modifier = Modifier) {
    val symbols = symbolRegex.findAll(cost.orEmpty()).map { it.groupValues[1] }.toList()
    if (symbols.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        symbols.forEach { ManaSymbol(it, size) }
    }
}

/** Color pips for a deck's identity (W, U, B...), as mana symbols. */
@Composable
fun ColorSymbols(letters: List<String>, size: Dp = 18.dp) {
    if (letters.isEmpty()) {
        ManaSymbol("C", size)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { letters.forEach { ManaSymbol(it, size) } }
}

/**
 * Card text with {T}, {2}, {G} and friends drawn as symbols in the line, sized to the text.
 * Used everywhere card text, costs, and rulings show, so text reads like the printed card.
 */
@Composable
fun ManaText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    if (!text.contains('{')) {
        Text(text, modifier = modifier, style = style, color = color, fontWeight = fontWeight, maxLines = maxLines, overflow = overflow)
        return
    }
    val (annotated, inline) = remember(text) {
        val ids = mutableSetOf<String>()
        val built: AnnotatedString = buildAnnotatedString {
            var last = 0
            symbolRegex.findAll(text).forEach { m ->
                append(text.substring(last, m.range.first))
                val id = "mana_" + m.groupValues[1]
                ids += id
                appendInlineContent(id, m.value)
                last = m.range.last + 1
            }
            append(text.substring(last))
        }
        built to ids.associateWith { id ->
            InlineTextContent(Placeholder(1.15.em, 1.15.em, PlaceholderVerticalAlign.Center)) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ManaSymbol(id.removePrefix("mana_"), minOf(maxWidth, maxHeight)) }
            }
        }
    }
    Text(annotated, modifier = modifier, style = style, color = color, fontWeight = fontWeight, maxLines = maxLines, overflow = overflow, inlineContent = inline)
}
