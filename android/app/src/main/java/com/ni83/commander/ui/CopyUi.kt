@file:OptIn(ExperimentalLayoutApi::class)

package com.ni83.commander.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ni83.commander.data.Deck
import com.ni83.commander.data.DeckCard
import com.ni83.commander.game.Copies
import com.ni83.commander.game.CopyExceptions
import com.ni83.commander.game.CopyFilter
import com.ni83.commander.game.CopyMode
import com.ni83.commander.game.CopySource
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Zone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Everything the copy picker needs to know about what is doing the copying. */
data class CopyRequest(
    val mode: CopyMode,
    /** The card or ability doing the copying ("Phyrexian Metamorph", "Helm of the Host"). */
    val copierName: String,
    /** Its text, shown so you can check the exceptions. */
    val copierText: String?,
    val filter: CopyFilter = Copies.filterOf(copierText),
    val exceptions: CopyExceptions = Copies.exceptionsFrom(copierText),
    /** ENTER: the card from your deck that is entering as a copy. */
    val enteringCard: DeckCard? = null,
    /** ENTER: or a card returning from your graveyard or exile. */
    val zoneCardId: String? = null,
    val zoneFrom: Zone? = null,
    /** BECOME: the permanent that changes. */
    val targetId: String? = null,
    /** Already know what to copy (token copy of this permanent): skips straight to the options. */
    val presetSource: CopySource? = null,
    val untilEndOfTurn: Boolean = false,
) {
    val title: String
        get() = when {
            mode == CopyMode.ENTER -> "$copierName enters as a copy of..."
            mode == CopyMode.BECOME -> "$copierName becomes a copy of..."
            presetSource != null -> "Token copy of ${presetSource.name}"
            copierName.isBlank() -> "Create a token copy of..."
            else -> "$copierName: token copy of..."
        }
}

private enum class CopyTab(val label: String) { BATTLEFIELD("Battlefield"), ZONES("Graveyard / exile"), ANY("Any card") }

/**
 * Pick what a copy effect copies: something on your battlefield, a card in your graveyard
 * or exile, or any card at all (an opponent's creature) by name. Then check the exceptions
 * the copying card read from its text, set how many tokens, and confirm.
 */
@Composable
fun CopyPickerDialog(
    request: CopyRequest,
    state: GameState,
    deck: Deck?,
    showArt: Boolean,
    artFor: ArtLookup,
    searchNames: suspend (String) -> List<String>,
    fetchCard: suspend (String) -> CopySource?,
    onConfirm: (source: CopySource, exceptions: CopyExceptions, count: Int, untilEndOfTurn: Boolean) -> Unit,
    onEnterAsItself: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var source by remember { mutableStateOf(request.presetSource) }
    var exceptions by remember { mutableStateOf(request.exceptions) }
    var count by remember { mutableIntStateOf(1) }
    var untilEot by remember { mutableStateOf(request.untilEndOfTurn) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .imePadding(),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        request.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Cancel") }
                }
                CopierText(request.copierText)

                val chosen = source
                if (chosen == null) {
                    SourceList(
                        request = request,
                        state = state,
                        deck = deck,
                        showArt = showArt,
                        artFor = artFor,
                        searchNames = searchNames,
                        fetchCard = fetchCard,
                        onPick = { source = it },
                        modifier = Modifier.weight(1f),
                    )
                    if (onEnterAsItself != null) {
                        OutlinedButton(onClick = onEnterAsItself, modifier = Modifier.fillMaxWidth()) {
                            Text("Don't copy: enter as ${request.copierName}")
                        }
                    }
                } else {
                    CopyOptions(
                        request = request,
                        state = state,
                        source = chosen,
                        exceptions = exceptions,
                        onExceptions = { exceptions = it },
                        count = count,
                        onCount = { count = it.coerceIn(1, 99) },
                        untilEot = untilEot,
                        onUntilEot = { untilEot = it },
                        showArt = showArt,
                        artFor = artFor,
                        onChange = if (request.presetSource == null) ({ source = null }) else null,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { onConfirm(chosen, exceptions, count, untilEot) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            when (request.mode) {
                                CopyMode.ENTER -> "Enter as ${chosen.name}"
                                CopyMode.TOKEN -> if (count == 1) "Create token copy" else "Create $count token copies"
                                CopyMode.BECOME -> "Become ${chosen.name}"
                            },
                        )
                    }
                }
                Spacer(Modifier.size(6.dp))
            }
        }
    }
}

@Composable
private fun CopierText(text: String?) {
    if (text.isNullOrBlank()) return
    var open by remember { mutableStateOf(false) }
    ManaText(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = if (open) Int.MAX_VALUE else 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = !open }
            .padding(bottom = 6.dp),
    )
}

/** One row in the source list. */
private data class Candidate(val source: CopySource, val isToken: Boolean = false, val nameOnly: Boolean = false)

@Composable
private fun SourceList(
    request: CopyRequest,
    state: GameState,
    deck: Deck?,
    showArt: Boolean,
    artFor: ArtLookup,
    searchNames: suspend (String) -> List<String>,
    fetchCard: suspend (String) -> CopySource?,
    onPick: (CopySource) -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val wantsCard = request.filter.card
    var tab by remember { mutableStateOf(if (wantsCard) CopyTab.ZONES else CopyTab.BATTLEFIELD) }
    var query by remember { mutableStateOf("") }
    var onlyMatching by remember { mutableStateOf(!request.filter.isAny) }
    var remote by remember { mutableStateOf<List<String>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchProblem by remember { mutableStateOf<String?>(null) }
    var loadingName by remember { mutableStateOf<String?>(null) }

    val q = query.trim()

    // Any card: ask Scryfall once typing pauses. Your deck's cards show instantly, even offline.
    LaunchedEffect(tab, q) {
        remote = emptyList()
        searchProblem = null
        if (tab != CopyTab.ANY || q.length < 2) return@LaunchedEffect
        delay(350)
        searching = true
        try {
            remote = searchNames(q)
        } catch (e: Exception) {
            searchProblem = "Card search failed (${e.message ?: "no connection"}). Your deck's cards still show."
        } finally {
            searching = false
        }
    }

    val battlefield = state.battlefield
        .filter { it.id != request.targetId }
        .map { Candidate(Copies.sourceOf(it), isToken = it.isToken) }
    val zones = state.graveyard.map { Candidate(Copies.sourceOf(it, "Graveyard")) } +
        state.exile.map { Candidate(Copies.sourceOf(it, "Exile")) }
    val deckCards = deck?.let { d -> d.commanders + d.cards }.orEmpty()

    val list: List<Candidate> = when (tab) {
        CopyTab.BATTLEFIELD -> battlefield
        CopyTab.ZONES -> zones
        CopyTab.ANY -> {
            val local = deckCards
                .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
                .map { Candidate(sourceOfDeckCard(it)) }
            val localNames = local.map { it.source.name }.toSet()
            local + remote.filter { it !in localNames }.map { Candidate(CopySource(name = it, from = "Any card"), nameOnly = true) }
        }
    }.filter { c -> q.isEmpty() || c.source.name.contains(q, ignoreCase = true) || c.nameOnly }
        .filter { c -> !onlyMatching || c.nameOnly || request.filter.matches(c.source, c.isToken) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CopyTab.entries.forEach { t ->
                val n = when (t) {
                    CopyTab.BATTLEFIELD -> battlefield.size
                    CopyTab.ZONES -> zones.size
                    CopyTab.ANY -> null
                }
                FilterChip(
                    selected = tab == t,
                    onClick = { tab = t },
                    label = { Text(if (n != null) "${t.label} ($n)" else t.label) },
                )
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(if (tab == CopyTab.ANY) "Card name (an opponent's creature, anything)" else "Search") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!request.filter.isAny) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Only ${request.filter.describe()}",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = onlyMatching, onCheckedChange = { onlyMatching = it })
            }
        }
        when {
            searching -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Searching all cards...", style = MaterialTheme.typography.bodySmall)
            }
            searchProblem != null -> Text(searchProblem.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            tab == CopyTab.ANY && q.length < 2 -> Text(
                "Type at least two letters to search every card. Your deck's cards are listed below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (list.isEmpty() && !searching) {
            Text(
                when (tab) {
                    CopyTab.BATTLEFIELD -> "Nothing on your battlefield matches. An opponent's permanent? Use Any card."
                    CopyTab.ZONES -> "Nothing in your graveyard or exile matches."
                    CopyTab.ANY -> if (q.length < 2) "" else "No cards found."
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        LazyColumn(Modifier.weight(1f)) {
            items(list) { c ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = loadingName == null) {
                            if (!c.nameOnly) {
                                onPick(c.source)
                            } else {
                                loadingName = c.source.name
                                scope.launch {
                                    val fetched = runCatching { fetchCard(c.source.name) }.getOrNull()
                                    loadingName = null
                                    if (fetched != null) onPick(fetched) else searchProblem = "Couldn't load ${c.source.name}. Check your signal."
                                }
                            }
                        }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showArt) {
                        CardThumb(c.source.name, c.source.scryfallId, lookup = !c.isToken || c.source.scryfallId != null, artFor = artFor)
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(c.source.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                        val detail = listOfNotNull(
                            c.source.typeLine.ifBlank { null },
                            c.source.ptLabel,
                            if (c.isToken) "token" else null,
                            c.source.from.takeIf { tab != CopyTab.BATTLEFIELD && it.isNotBlank() },
                        ).joinToString("  ")
                        if (detail.isNotBlank()) {
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (loadingName == c.source.name) CircularProgressIndicator(Modifier.size(20.dp))
                }
                HorizontalDivider()
            }
        }
    }
}

private fun sourceOfDeckCard(card: DeckCard): CopySource = CopySource(
    name = card.name,
    scryfallId = card.scryfallId,
    typeLine = card.typeLine,
    oracleText = card.oracleText,
    power = card.power,
    toughness = card.toughness,
    colors = card.colors,
    from = "Your deck",
)

@Composable
private fun CopyOptions(
    request: CopyRequest,
    state: GameState,
    source: CopySource,
    exceptions: CopyExceptions,
    onExceptions: (CopyExceptions) -> Unit,
    count: Int,
    onCount: (Int) -> Unit,
    untilEot: Boolean,
    onUntilEot: (Boolean) -> Unit,
    showArt: Boolean,
    artFor: ArtLookup,
    onChange: (() -> Unit)?,
    modifier: Modifier,
) {
    val preview = Copies.typeLineWith(source.typeLine, exceptions)
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (showArt) {
                    CardThumb(source.name, source.scryfallId, lookup = true, artFor = artFor)
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(source.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        listOfNotNull(preview.ifBlank { null }, ptPreview(source, exceptions)).joinToString("  "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    source.from.takeIf { it.isNotBlank() }?.let {
                        Text("From: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (onChange != null) TextButton(onClick = onChange) { Text("Change") }
            }
        }
        source.oracleText?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }

        Text("Exceptions", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "Read from ${request.copierName}'s text. Change them if the card says something different.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val typeChoices = (listOf("Artifact") + exceptions.addTypes).distinct()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            typeChoices.forEach { t ->
                val on = t in exceptions.addTypes
                FilterChip(
                    selected = on,
                    onClick = { onExceptions(exceptions.copy(addTypes = if (on) exceptions.addTypes - t else exceptions.addTypes + t)) },
                    label = { Text("Also ${t.lowercase()}") },
                )
            }
            FilterChip(
                selected = exceptions.notLegendary,
                onClick = { onExceptions(exceptions.copy(notLegendary = !exceptions.notLegendary)) },
                label = { Text("Not legendary") },
            )
            FilterChip(
                selected = exceptions.haste,
                onClick = { onExceptions(exceptions.copy(haste = !exceptions.haste)) },
                label = { Text("Haste") },
            )
        }
        Stepper(
            label = "Extra +1/+1 counters",
            value = exceptions.plusCounters,
            min = 0,
            onChange = { onExceptions(exceptions.copy(plusCounters = it.coerceIn(0, 99))) },
        )
        if (exceptions.power != null && exceptions.toughness != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Base P/T set to ${exceptions.power}/${exceptions.toughness}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { onExceptions(exceptions.copy(power = null, toughness = null)) }) { Text("Use copied P/T") }
            }
        }
        exceptions.extraText.forEach { extra ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Also has: \"$extra\"", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { onExceptions(exceptions.copy(extraText = exceptions.extraText - extra)) }) { Text("Remove") }
            }
        }

        when (request.mode) {
            CopyMode.TOKEN -> Stepper(label = "How many tokens", value = count, min = 1, onChange = onCount)
            CopyMode.BECOME -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Until end of turn", style = MaterialTheme.typography.titleSmall)
                    Text("Turns back into itself when the turn passes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = untilEot, onCheckedChange = onUntilEot)
            }
            CopyMode.ENTER -> Unit
        }

        val legendary = preview.contains("Legendary", ignoreCase = true)
        if (legendary && request.mode != CopyMode.BECOME && state.battlefield.any { it.name == source.name && it.typeLine.contains("Legendary", ignoreCase = true) }) {
            Text(
                "Legend rule: you'll control two legendary ${source.name}. Keep one and put the other in the graveyard.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(
            "Copies get the name, types, text, colors, and printed P/T. Counters, tapped, Auras, and Equipment are not copied." +
                if (request.mode == CopyMode.BECOME) " This permanent keeps its own counters and attachments." else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun ptPreview(source: CopySource, exceptions: CopyExceptions): String? {
    val p = exceptions.power?.toString() ?: source.power
    val t = exceptions.toughness?.toString() ?: source.toughness
    return if (p != null && t != null) "$p/$t" else null
}
