@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ni83.commander.game.Keywords
import com.ni83.commander.game.TokenPlan
import com.ni83.commander.game.TokenSpec
import kotlinx.coroutines.launch

/**
 * Making tokens: pick one, pick how many, Create. Nothing is made until you press Create,
 * so a stray tap can't drop tokens on the board. Your deck's tokens come first (with
 * Scryfall's pictures when matched), then ones you've made before, common ones, and every
 * token there is (Forge's whole token list, offline: search "elemental", "4/4", "haste").
 * Doublers on your battlefield (Anointed Procession, Parallel Lives, Doubling Season...)
 * are shown and applied, and the selection stays so you can make more of the same.
 */
@Composable
fun TokenPicker(
    deckTokens: List<TokenSpec>,
    recent: List<TokenSpec>,
    common: List<TokenSpec>,
    /** Every token there is, searched offline. */
    every: List<TokenSpec>,
    status: String?,
    artFor: ArtLookup,
    plan: (TokenSpec, Int) -> TokenPlan,
    searchOnline: suspend (String) -> List<TokenSpec>,
    onCreate: (spec: TokenSpec, count: Int, tapped: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<TokenSpec?>(null) }
    var count by remember { mutableIntStateOf(1) }
    var tapped by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf<List<TokenSpec>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf("") }
    var made by remember { mutableStateOf<String?>(null) }

    fun pick(t: TokenSpec) {
        selected = t
        count = t.amount.coerceIn(1, 50)
        tapped = false
    }

    if (custom) {
        CustomTokenForm(onCreate = { pick(it); custom = false }, onBack = { custom = false })
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // What you're about to make, how many, and the Create button. Always visible.
        val sel = selected
        if (sel == null) {
            Text(
                "Tap a token below, choose how many, then Create.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val p = plan(sel, count)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CardThumb(sel.name, sel.scryfallId, lookup = sel.scryfallId != null, artFor = artFor)
                        Column(Modifier.weight(1f)) {
                            Text(sel.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (sel.abilities.isNotBlank()) {
                                Text(sel.abilities, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(1, 2, 3, 4, 5).forEach { n ->
                            CountChip("$n", selected = count == n, modifier = Modifier.weight(1f)) { count = n }
                        }
                        IconButton(onClick = { count = (count - 1).coerceAtLeast(1) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Remove, contentDescription = "One fewer")
                        }
                        Text("$count", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
                        IconButton(onClick = { count = (count + 1).coerceAtMost(99) }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Filled.Add, contentDescription = "One more")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = tapped, onCheckedChange = { tapped = it })
                        Text("Enters tapped", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                    if (p.reasons.isNotEmpty()) {
                        Text(
                            p.reasons.joinToString(", ") + ": makes ${p.total}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Surface(
                        onClick = {
                            onCreate(sel, count, tapped)
                            made = "Made ${p.total} × ${sel.label}" + if (p.extras.isNotEmpty()) " and " + p.extras.joinToString { "${it.second} × ${it.first.label}" } else ""
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Create ${p.total}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        made?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search every token (Elemental, Treasure, 4/4, haste...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        status?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        val q = search.trim()
        fun matches(t: TokenSpec) = q.isEmpty() || t.label.contains(q, true) || t.abilities.contains(q, true) ||
            t.typeLine.contains(q, true) || t.sources.any { it.contains(q, true) }
        val deckKeys = deckTokens.map { it.key }.toSet()
        val recentShown = recent.filter { it.key !in deckKeys && matches(it) }
        val recentKeys = recentShown.map { it.key }.toSet()
        val sections = listOf(
            "YOUR DECK MAKES" to deckTokens.filter { matches(it) },
            "MADE BEFORE" to recentShown,
            "COMMON" to common.filter { it.key !in deckKeys && it.key !in recentKeys && matches(it) },
            // Every token: with a search, all that match; without one, the whole list (it scrolls).
            "EVERY TOKEN" to every.filter { t -> t.key !in deckKeys && t.key !in recentKeys && common.none { it.key == t.key } && matches(t) },
            "FROM SCRYFALL" to (if (searched == q) online.filter { o -> deckTokens.none { it.key == o.key } } else emptyList()),
        ).filter { it.second.isNotEmpty() }

        LazyColumn(Modifier.heightIn(max = 320.dp)) {
            sections.forEach { (title, list) ->
                item(key = "h_$title") {
                    Text(
                        "$title · ${list.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    )
                }
                items(list, key = { "$title|${it.key}" }) { t ->
                    TokenRow(t, selected = selected?.key == t.key, artFor = artFor) { pick(t) }
                }
            }
            if (q.length >= 2) {
                item(key = "online") {
                    TextButton(
                        enabled = !searching,
                        onClick = {
                            searching = true
                            scope.launch {
                                online = runCatching { searchOnline(q) }.getOrDefault(emptyList())
                                searched = q
                                searching = false
                            }
                        },
                    ) {
                        Text(
                            when {
                                searching -> "Searching Scryfall..."
                                searched == q && online.isEmpty() -> "No Scryfall tokens for \"$q\" (or no signal)"
                                else -> "Search Scryfall for \"$q\" tokens"
                            },
                        )
                    }
                }
            }
            item(key = "custom") {
                TextButton(onClick = { custom = true }) { Text("Make a custom token...") }
            }
        }
    }
}

@Composable
private fun TokenRow(t: TokenSpec, selected: Boolean, artFor: ArtLookup, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CardThumb(t.name, t.scryfallId, lookup = t.scryfallId != null, artFor = artFor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (t.amount > 1) Text("  ×${t.amount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val keywords = Keywords.printed(t.abilities)
            if (keywords.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    keywords.forEach {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            } else if (t.abilities.isNotBlank()) {
                ManaText(t.abilities, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (t.sources.isNotEmpty()) {
                Text(
                    "From: ${t.sources.joinToString()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun CountChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(36.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) { Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
    }
}
