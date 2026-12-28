@file:OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.ni83.commander.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ni83.commander.game.Animate
import com.ni83.commander.game.Attachments
import com.ni83.commander.game.BasicLands
import com.ni83.commander.game.BoardEffects
import com.ni83.commander.game.Choices
import com.ni83.commander.game.ColorChanges
import com.ni83.commander.game.Combat
import com.ni83.commander.game.Copies
import com.ni83.commander.game.CounterKinds
import com.ni83.commander.game.Counters
import com.ni83.commander.game.Dynamic
import com.ni83.commander.game.DynamicCount
import com.ni83.commander.game.EffectSummary
import com.ni83.commander.game.Etb
import com.ni83.commander.game.Faces
import com.ni83.commander.game.GameRules
import com.ni83.commander.game.GameState
import com.ni83.commander.game.Goad
import com.ni83.commander.game.Keywords
import com.ni83.commander.game.LifeTotals
import com.ni83.commander.game.Loyalty
import com.ni83.commander.game.LoyaltyAbility
import com.ni83.commander.game.ManaPool
import com.ni83.commander.game.ManaType
import com.ni83.commander.game.Permanent
import com.ni83.commander.game.Player
import com.ni83.commander.game.PlayerCounter
import com.ni83.commander.game.PlayerCounters
import com.ni83.commander.game.StaticEffects
import com.ni83.commander.game.Stats
import com.ni83.commander.game.Step
import com.ni83.commander.game.Tapping
import com.ni83.commander.game.TriggerScanner
import com.ni83.commander.game.Zone

// Shared look for the redesigned game screen. Every color comes from the theme.

private val CardShape = RoundedCornerShape(18.dp)

@Composable
private fun bigNumberStyle(size: Int) =
    MaterialTheme.typography.displayLarge.copy(fontSize = size.sp, lineHeight = (size + 4).sp, fontWeight = FontWeight.Bold)

// ---------------------------------------------------------------------------
// Header, step bar, tabs, dock
// ---------------------------------------------------------------------------

/** Deck name above "Turn 6 · Your turn", with Undo and the menu on the right. */
@Composable
fun GameHeader(
    deckName: String,
    state: GameState,
    inSandbox: Boolean,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    // Icons and the turn line follow the theme (they were black on dark themes).
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Row(
        modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f)) {
            Text(
                deckName.ifBlank { "No deck" } + if (inSandbox) "  ·  sandbox" else "",
                style = MaterialTheme.typography.labelMedium,
                color = if (inSandbox) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Turn ${state.turn}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "  ·  " + if (state.isMyTurn) "Your turn" else "${state.activePlayer?.name ?: "?"}'s turn",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (state.isMyTurn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
    }
}

/** Thin progress bar of your turn's steps; tap it to open the full checklist. */
@Composable
fun StepBar(step: Step, nextLabel: String, expanded: Boolean, onToggle: () -> Unit, onNext: () -> Unit) {
    val steps = Step.entries.filter { !it.isCombatDetail || it == step }
    val current = steps.indexOf(step)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = if (expanded) "Hide the checklist" else "Show the checklist", onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            steps.forEachIndexed { i, _ ->
                val color = when {
                    i < current -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    i == current -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Box(
                    Modifier
                        .weight(if (i == current) 1.6f else 1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(color),
                )
            }
        }
        Text(step.short, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Surface(
            onClick = onNext,
            shape = RoundedCornerShape(16.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
        ) {
            Text(
                "Next: $nextLabel",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** Players / Battlefield / Zones as one rounded segmented control. */
@Composable
fun SegmentedTabs(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Surface(
                onClick = { onSelect(i) },
                modifier = Modifier.weight(1f).height(40.dp),
                shape = RoundedCornerShape(10.dp),
                color = if (on) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * One big Pass turn button, with Mana, Proliferate, Ask, and (for decks that count spells)
 * the opponents' spell counter as smaller squares beside it.
 */
@Composable
fun GameDock(
    manaTotal: Int?,
    showProliferate: Boolean,
    showAsk: Boolean,
    onMana: () -> Unit,
    onProliferate: () -> Unit,
    onAsk: () -> Unit,
    onPass: () -> Unit,
    /** Spells this turn, yours and opponents'; null hides the square. */
    spells: Pair<Int, Int>? = null,
    onOpponentCast: () -> Unit = {},
    /** Cards in your hand; null hides the square. */
    hand: Int? = null,
    onHand: () -> Unit = {},
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (manaTotal != null) {
                DockSquare(label = if (manaTotal > 0) "$manaTotal" else "Mana", highlight = manaTotal > 0, description = "Mana pool, $manaTotal", onClick = onMana) {
                    ManaDrop()
                }
            }
            if (showProliferate) {
                DockSquare(label = "Prolif.", highlight = false, description = "Proliferate", onClick = onProliferate) {
                    Text("+", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            if (hand != null) {
                DockSquare(label = "Hand", highlight = false, description = "Hand, $hand cards", onClick = onHand) {
                    Text("$hand", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            if (spells != null) {
                DockSquare(label = "Opp. cast", highlight = spells.second > 0, description = "An opponent cast a spell. You ${spells.first}, opponents ${spells.second} this turn", onClick = onOpponentCast) {
                    Text("${spells.first}·${spells.second}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
            if (showAsk) {
                DockSquare(label = "Ask", highlight = false, description = "Ask AI", onClick = onAsk) {
                    Text("?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            Surface(
                onClick = onPass,
                modifier = Modifier.weight(1f).height(56.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pass turn", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun DockSquare(label: String, highlight: Boolean, description: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(56.dp).semantics(mergeDescendants = true) { contentDescription = description },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            icon()
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ManaDrop() {
    Box(
        Modifier
            .size(16.dp)
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 8.dp, bottomEnd = 2.dp))
            .rotate(45f)
            .background(MaterialTheme.colorScheme.primary),
    )
}

// ---------------------------------------------------------------------------
// Players
// ---------------------------------------------------------------------------

/**
 * Every player, you included, as the same big tile in turn order (you, then whoever plays after
 * you): the life total big and colored by how low it is, - and + under it (tap 1, hold for the
 * life step), what changed this turn, and bars for the commander damage they've taken (of 21)
 * and poison (of 10). Tap a name for everything else. Hold an opponent's name to pick them up and
 * drop them on another seat; the lock turns that off. Your counters and tax are below the tiles.
 */
@Composable
fun PlayersView(
    state: GameState,
    update: Update,
    lifeStep: Int,
    onDetails: (Player) -> Unit,
    /** Commander damage, opened on a player (null: you). */
    onCommanderDamage: (Player?) -> Unit,
    /** Life history, for a player (null: everyone). */
    onHistory: (Player?) -> Unit,
    locked: Boolean = false,
    onToggleLock: () -> Unit = {},
    onFullScreen: (() -> Unit)? = null,
    footer: @Composable () -> Unit = {},
) {
    val me = state.me
    val others = GameRules.othersAfterMe(state).filter { !it.isMe }
    // With one opponent the order can't change, so no moving or lock.
    val canMove = others.size >= 2
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Tap − or + for 1, hold for $lifeStep. Tap a name for more" + if (canMove && !locked) "; hold a name to move them." else ".",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (onFullScreen != null) IconButton(onClick = onFullScreen) {
                Icon(Icons.Filled.Fullscreen, contentDescription = "Life full screen", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (canMove) IconButton(onClick = onToggleLock) {
                Icon(
                    if (locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    contentDescription = if (locked) "Unlock the seat order" else "Lock the seat order",
                    tint = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Commander damage and the life history, one tap from the life totals.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickButton(Icons.Filled.Shield, "Commander damage", Modifier.weight(1f)) { onCommanderDamage(null) }
            QuickButton(Icons.Filled.History, "Life history", Modifier.weight(1f)) { onHistory(null) }
        }
        PlayerGrid(state, me, others, lifeStep, update, locked || !canMove, onDetails, onCommanderDamage, onHistory)
        if (others.size > 1) EachOpponentBar(others, update)
        if (me != null) MyCounters(me, state, update, onDetails = { onDetails(me) })
        footer()
        Spacer(Modifier.height(8.dp))
    }
}

/** Drains and the like: every opponent still in loses (or gains) the same amount at once. */
@Composable
private fun EachOpponentBar(others: List<Player>, update: Update) {
    val batcher = LocalLifeBatcher.current
    fun all(n: Int) {
        val alive = others.filter { !it.isDeadByRules }
        if (batcher != null) alive.forEach { batcher.bump(it, n) }
        else update("Each opponent ${signed(n)} life") { st ->
            st.copy(players = st.players.map { p -> if (alive.any { it.id == p.id }) p.copy(life = p.life + n) else p })
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Each opponent", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        listOf(-1, -2, -3, 1).forEach { n ->
            Surface(
                onClick = { all(n) },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (n < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(width = 48.dp, height = 40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Text(signed(n), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

/** All the tiles, two to a row; opponents can be picked up (hold) and dropped on another to swap seats. */
@Composable
private fun PlayerGrid(
    state: GameState,
    me: Player?,
    others: List<Player>,
    lifeStep: Int,
    update: Update,
    locked: Boolean,
    onDetails: (Player) -> Unit,
    onCommanderDamage: (Player?) -> Unit,
    onHistory: (Player?) -> Unit,
) {
    val bounds = remember { HashMap<String, Rect>() }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var hoverId by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    fun drop() {
        val from = dragId
        val to = hoverId
        dragId = null
        hoverId = null
        dragOffset = Offset.Zero
        if (from == null || to == null || from == to) return
        val ids = others.map { it.id }.toMutableList()
        val toIndex = ids.indexOf(to)
        ids.remove(from)
        ids.add(toIndex, from)
        val order = listOfNotNull(me?.id) + ids
        val names = state.players.associate { it.id to it.name }
        update("Turn order: " + order.joinToString(" → ") { names[it].orEmpty() }) { GameRules.reorder(it, order) }
    }

    val everyone = listOfNotNull(me) + others
    everyone.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { p ->
                val dragging = dragId == p.id
                val movable = !p.isMe && !locked
                PlayerTile(
                    p = p,
                    state = state,
                    lifeStep = lifeStep,
                    update = update,
                    seat = if (p.isMe) 0 else others.indexOf(p) + 1,
                    highlighted = hoverId == p.id,
                    dragging = dragging,
                    movable = movable,
                    onCommanderDamage = { onCommanderDamage(p) },
                    onHistory = { onHistory(p) },
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { if (!p.isMe) bounds[p.id] = it.boundsInRoot() }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            if (dragging) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.05f
                                scaleY = 1.05f
                                alpha = 0.92f
                            }
                        },
                    gestures = Modifier.pointerInput(movable, p.id, others.map { it.id }) {
                        tapOrHold(
                            locked = !movable,
                            onTap = { onDetails(p) },
                            onPickUp = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragId = p.id
                                dragOffset = Offset.Zero
                            },
                            onMove = { delta ->
                                dragOffset += delta
                                val center = bounds[p.id]?.center?.plus(dragOffset)
                                hoverId = center?.let { c -> bounds.entries.firstOrNull { it.key != p.id && it.value.contains(c) }?.key }
                            },
                            onDrop = { drop() },
                        )
                    },
                )
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/**
 * Tap: [onTap]. Hold past the long-press time: pick up ([onPickUp]), follow the finger
 * ([onMove]), let go ([onDrop]). Locked: a hold does nothing. A drag that starts as a scroll
 * stays a scroll.
 */
private suspend fun PointerInputScope.tapOrHold(
    locked: Boolean,
    onTap: () -> Unit,
    onPickUp: () -> Unit,
    onMove: (Offset) -> Unit,
    onDrop: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var timedOut = false
        val up = try {
            withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
        } catch (e: PointerEventTimeoutCancellationException) {
            timedOut = true
            null
        }
        if (!timedOut) {
            if (up != null) {
                up.consume()
                onTap()
            }
            return@awaitEachGesture
        }
        if (locked) {
            // Held while locked: wait for the finger to lift and do nothing.
            while (true) {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
            return@awaitEachGesture
        }
        onPickUp()
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                change.consume()
                break
            }
            val delta = change.positionChange()
            change.consume()
            if (delta != Offset.Zero) onMove(delta)
        }
        onDrop()
    }
}

/** One player's life: name and status, the number, - and +, this turn's change, and their bars. */
@Composable
private fun PlayerTile(
    p: Player,
    state: GameState,
    lifeStep: Int,
    update: Update,
    seat: Int,
    highlighted: Boolean,
    dragging: Boolean,
    movable: Boolean,
    onCommanderDamage: () -> Unit,
    onHistory: () -> Unit,
    modifier: Modifier,
    gestures: Modifier,
) {
    val active = state.activePlayer?.id == p.id
    val out = p.isDeadByRules
    val bump = rememberLifeBump(p, update)
    val pending = pendingLife(p.id)
    val shown = p.life + pending
    val turnChange = LifeTotals.thisTurn(state, p.id)
    val bars = LifeTotals.commanderBars(state, p) + listOfNotNull(LifeTotals.poisonBar(p))
    val lifeColor = when {
        out || shown <= 0 -> MaterialTheme.colorScheme.error
        pending != 0 -> MaterialTheme.colorScheme.primary
        shown <= 10 -> MaterialTheme.colorScheme.error
        shown <= 20 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurface
    }
    FramedCard(
        // You in your commanders' colors; everyone else plain, the player whose turn it is in the theme color.
        frame = if (p.isMe) commanderFrame(state, MaterialTheme.colorScheme.primary) else listOf(
            when {
                highlighted || dragging -> MaterialTheme.colorScheme.secondary
                active -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            },
        ),
        shape = CardShape,
        legendary = active,
        modifier = modifier.alpha(if (out && !dragging) 0.5f else 1f),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Name and status: tap for details, hold to move (opponents, unless locked).
            Column(Modifier.fillMaxWidth().then(gestures), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (movable) Icon(Icons.Filled.DragIndicator, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Text(
                        if (p.isMe) "${p.name} (you)" else p.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                val status = listOfNotNull(
                    when {
                        out -> "Out"
                        active -> if (p.isMe) "Your turn" else "Their turn"
                        p.isMe -> null
                        seat == 1 -> "Plays after you"
                        else -> "${ordinal(seat)} after you"
                    },
                ) + markerBadges(state, p)
                if (status.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        status.forEach { label ->
                            if (label == "Their turn" || label == "Your turn" || label == "Out" || label == "Monarch" || label == "Initiative") Badge(label)
                            else Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Text(
                "$shown",
                style = bigNumberStyle(if (state.players.size <= 2) 72 else 60),
                color = lifeColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
            // What's waiting to be applied (tap to cancel), or what changed this turn (tap for their history).
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    pending != 0 -> PendingLifeChip(p.id, compact = true)
                    turnChange != 0 -> Text(
                        "${signed(turnChange)} this turn",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (turnChange < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClickLabel = "Life history", onClick = onHistory).padding(horizontal = 6.dp),
                    )
                    else -> Text(" ", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (!out) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LifeButton("−", "${p.name} loses 1, hold for $lifeStep", Modifier.weight(1f), danger = true, onTap = { bump(-1) }, onHold = { bump(-lifeStep) })
                    LifeButton("+", "${p.name} gains 1, hold for $lifeStep", Modifier.weight(1f), onTap = { bump(1) }, onHold = { bump(lifeStep) })
                }
            }
            // Commander damage (and poison) they've taken: tap to change it.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Commander damage", onClick = onCommanderDamage).padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Text(
                        if (bars.isEmpty()) "Commander damage" else if (p.isMe) "Damage you've taken" else "Damage they've taken",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                bars.forEach { DamageBar(it) }
            }
        }
    }
}

/** A wide, labeled button above the life totals (commander damage, the life history). */
@Composable
private fun QuickButton(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.height(44.dp),
    ) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "Bob 6/21" over a bar that turns red near lethal. */
@Composable
private fun DamageBar(bar: LifeTotals.Bar) {
    val color = when {
        bar.lethal -> MaterialTheme.colorScheme.error
        bar.close -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(bar.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                "${bar.value}/${bar.max}" + if (bar.lethal) " lethal" else "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = color,
            )
        }
        LinearProgressIndicator(
            progress = { (bar.value.toFloat() / bar.max).coerceIn(0f, 1f) },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
        )
    }
}

/** Your counters (poison always, plus what the deck uses), commander tax, and Details. */
@Composable
private fun MyCounters(me: Player, state: GameState, update: Update, onDetails: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Your counters", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val tax = (0 until me.commanderCount).map { me.tax(it) }.filter { it > 0 }
            if (tax.isNotEmpty()) Text("Tax +" + tax.joinToString(" / +"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onDetails, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Details") }
        }
        PlayerCounters.shown(state, me).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { kind ->
                    val value = me.counter(kind)
                    MiniCounter(kind.short, value, Modifier.weight(1f), danger = kind == PlayerCounter.POISON && value >= LifeTotals.POISON_LETHAL, max = kind.max) { v -> update.playerCounter(me, kind, v) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        AddPlayerCounter(PlayerCounters.addable(state)) { update.addPlayerCounter(it) }
    }
}

/** Your commanders' colors (in play or in the command zone), or [fallback] when there's none to read. */
private fun commanderFrame(state: GameState, fallback: Color): List<Color> {
    val colors = (state.battlefield.filter { it.isCommander }.flatMap { it.colors } + state.commandZone.flatMap { it.colors }).distinct()
    return if (colors.isEmpty()) listOf(fallback) else ManaFrame.of(colors, "")
}

private fun markerBadges(state: GameState, p: Player): List<String> = listOfNotNull(
    if (state.monarchId == p.id) "Monarch" else null,
    if (state.initiativeId == p.id) "Initiative" else null,
)

@Composable
private fun Badge(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun MiniCounter(label: String, value: Int, modifier: Modifier, danger: Boolean = false, max: Int = 0, onChange: (Int) -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onChange((value - 1).coerceAtLeast(0)) }, enabled = value > 0, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Less $label", modifier = Modifier.size(16.dp))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "$value",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onChange(value + 1) }, enabled = max <= 0 || value < max, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "More $label", modifier = Modifier.size(16.dp))
        }
    }
}

private fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

/** A big - or + on a tile: tap for 1, hold for the life step. */
@Composable
private fun LifeButton(symbol: String, description: String, modifier: Modifier, danger: Boolean = false, onTap: () -> Unit, onHold: () -> Unit) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .combinedClickable(onClick = onTap, onLongClick = onHold, onClickLabel = description),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}

/** Everything about one player, in a sheet: the full player card. */
@Composable
fun PlayerDetailSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            content()
        }
    }
}

// ---------------------------------------------------------------------------
// Battlefield
// ---------------------------------------------------------------------------

/** One row on the battlefield: a single permanent or a group of identical tokens. */
private data class BoardRow(val first: Permanent, val members: List<Permanent>) {
    val count: Int get() = members.size
}

private fun groupKey(p: Permanent, groupBasics: Boolean): String? =
    // Tokens, and basic lands (4 Swamps is one row; tapped ones are a row of their own) unless each is set to its own row.
    if ((!p.isToken && (!groupBasics || BasicLands.of(p) == null)) || p.attachedTo != null) null
    // Same name isn't enough: Wurmcoil's deathtouch and lifelink Wurms, attacking or sick ones, stay apart.
    else listOf(
        p.name, p.tapped, p.counters, p.tempPower, p.tempToughness, p.nextTurnPower, p.nextTurnToughness, p.keywordsAdded, p.keywordsTurn, p.keywordsNextTurn, p.keywordsRemoved, p.copyOf, p.typeLine,
        p.oracleText, p.basePower, p.baseToughness, p.colors, p.attacking, p.sick, p.atEndStep, p.animated, p.goadedBy, p.gained, p.gainedTurn, p.addedTypes,
    ).joinToString("|")

private fun rowsOf(list: List<Permanent>, expanded: Set<String>, groupBasics: Boolean): List<BoardRow> {
    val out = mutableListOf<BoardRow>()
    val groups = LinkedHashMap<String, MutableList<Permanent>>()
    for (p in list) {
        val key = groupKey(p, groupBasics)
        if (key == null || key in expanded) out += BoardRow(p, listOf(p))
        else groups.getOrPut(key) { mutableListOf() }.add(p)
    }
    groups.values.forEach { members -> out += BoardRow(members.first(), members) }
    return out
}

private enum class BoardFilter(val label: String) { ALL("All"), CREATURES("Creatures"), OTHER("Other") }

/**
 * The battlefield in sections (creatures, planeswalkers, artifacts and enchantments, lands),
 * identical tokens grouped as one row, tapped cards dimmed. Tap a card for its sheet,
 * long-press for the full card text.
 */
@Composable
fun BattlefieldView(
    state: GameState,
    update: Update,
    showArt: Boolean,
    artFor: ArtLookup,
    showMana: Boolean,
    onManaOpen: () -> Unit,
    onManaEmpty: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (Permanent) -> Unit,
    onInfo: (Permanent) -> Unit,
    onTap: (Permanent) -> Unit,
    addCounters: (permanentId: String, type: String, amount: Int, label: String) -> Unit,
    onLoyalty: (Permanent, LoyaltyAbility) -> Unit,
    onPump: (PumpRequest) -> Unit,
    onLoyaltyChange: (Permanent, Int) -> Unit,
    onAttack: () -> Unit = {},
    onCombatDamage: () -> Unit = {},
    onBlock: () -> Unit = {},
    onTheirDeaths: () -> Unit = {},
    onBasics: () -> Unit = {},
    /** Basic lands as one row per kind ("Swamp ×6"), or each on its own. */
    groupBasics: Boolean = true,
) {
    var filter by rememberSaveable { mutableStateOf(BoardFilter.ALL.name) }
    // Something of yours triggers when an opponent's creature dies (Blood Artist, Black Market): a button for it.
    val watchesTheirs = remember(state.battlefield, state.learned) { runCatching { Etb.opponentsDied(state, listOf(Etb.theirCreature())).isNotEmpty() }.getOrDefault(false) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    val stats = StaticEffects.compute(state)
    // Colors now, after Painter's Servant and friends: back to their own when the card leaves.
    val painted = remember(state) { ColorChanges.changes(state) }
    val names = state.battlefield.associate { it.id to it.name }
    val creatures = state.battlefield.filter { it.isCreature }
    val others = state.battlefield.filter { !it.isCreature }

    val sections: List<Pair<String, List<Permanent>>> = buildList {
        val f = BoardFilter.valueOf(filter)
        if (f != BoardFilter.OTHER) add("Creatures" to creatures.sortedByDescending { it.isCommander })
        if (f != BoardFilter.CREATURES) {
            add("Planeswalkers" to others.filter { Loyalty.isPlaneswalker(it) })
            add("Artifacts and enchantments" to others.filter { !Loyalty.isPlaneswalker(it) && !it.typeLine.contains("Land", true) })
            add("Lands" to others.filter { it.typeLine.contains("Land", true) })
        }
    }.filter { it.second.isNotEmpty() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
    ) {
        if (showMana && state.mana.isNotEmpty()) {
            item(key = "mana") { ManaStrip(state, onManaOpen, onManaEmpty) }
        }
        item(key = "filters") {
            // The pills scroll sideways when they don't fit, so + (add or search a card) always stays on screen.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                ) {
                    BoardFilter.entries.forEach { f ->
                        val n = when (f) { BoardFilter.ALL -> state.battlefield.size; BoardFilter.CREATURES -> creatures.size; BoardFilter.OTHER -> others.size }
                        FilterPill("${f.label} $n", selected = filter == f.name) { filter = f.name }
                    }
                    Spacer(Modifier.width(6.dp))
                    if (watchesTheirs) FilterPill("Theirs died", selected = false) { onTheirDeaths() }
                    if (creatures.isNotEmpty()) FilterPill("Pump", selected = false) { onPump(PumpRequest(creatures.map { it.id }, all = true)) }
                    FilterPill("Basics", selected = false) { onBasics() }
                }
                Surface(onClick = onAdd, shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, contentDescription = "Add a card or token") }
                }
            }
        }
        if (state.battlefield.isEmpty()) {
            item(key = "empty") {
                Text("Nothing here yet. Tap + to add a card from your deck or a token.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp))
            }
        }
        sections.forEach { (title, list) ->
            item(key = "h_$title") {
                // Like a card's type line: the section, a rule, and on Creatures the combat button.
                TypeLine("$title · ${list.size}", Modifier.padding(start = 2.dp, top = 6.dp)) {
                    // Attack from the creatures header; once attacking, Combat damage. On an opponent's turn, Block.
                    if (title == "Creatures") {
                        when {
                            !state.isMyTurn -> FilterPill("Block", selected = false) { onBlock() }
                            list.any { it.attacking } -> FilterPill("Combat damage", selected = true) { onCombatDamage() }
                            else -> FilterPill("Attack", selected = false) { onAttack() }
                        }
                    }
                    // Tap some of each basic at once.
                    if (title == "Lands" && list.any { !it.tapped && BasicLands.of(it) != null }) FilterPill("Tap basics", selected = false) { onBasics() }
                }
            }
            items(rowsOf(list, expanded, groupBasics), key = { it.first.id }) { row ->
                val p = row.first
                BoardCard(
                    p = p,
                    changed = painted[p.id],
                    count = row.count,
                    stats = stats[p.id],
                    effect = BoardEffects.summarize(p, state),
                    canTap = Tapping.canTap(p, state),
                    attachedToName = p.attachedTo?.let { names[it] } ?: Attachments.hostName(state, p),
                    state = state,
                    showArt = showArt,
                    artFor = artFor,
                    onClick = { onOpen(p) },
                    onLongClick = { onInfo(p) },
                    onExpand = if (row.count > 1) ({ groupKey(p, groupBasics)?.let { expanded = expanded + it } }) else null,
                    onTap = { onTap(p) },
                    onPlus = { addCounters(p.id, Counters.PLUS, 1, "${p.name} +1/+1 counter") },
                    onMinus = {
                        if (p.plusCounters > 0) update.permanent(p.id, "${p.name} -1 +1/+1 counter") { GameRules.addCounter(it, Counters.PLUS, -1) }
                        else update.permanent(p.id, "${p.name} -1/-1 counter") { GameRules.addCounter(it, Counters.MINUS, 1) }
                    },
                    onLoyalty = { onLoyalty(p, it) },
                    onPump = { onPump(PumpRequest(row.members.map { it.id })) },
                    onLoyaltyChange = { onLoyaltyChange(p, it) },
                    onCount = { key, label, v -> update("${p.name}: $label = $v") { Dynamic.setManual(it, p.id, key, v) } },
                    onCounter = { type, d ->
                        if (d > 0) addCounters(p.id, type, d, "${p.name} +$d ${type.lowercase()} counter")
                        else update.permanent(p.id, "${p.name} $d ${type.lowercase()} counter") { GameRules.addCounter(it, type, d) }
                    },
                )
            }
        }
        item(key = "anthem") { ManualAnthem(state, update) }
    }
}

@Composable
private fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
        contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
private fun ManaStrip(state: GameState, onOpen: () -> Unit, onEmpty: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Mana", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            ManaType.entries.filter { ManaPool.get(state, it) > 0 }.forEach { t ->
                ManaSymbol(t, size = 24)
                Text("${ManaPool.get(state, t)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 3.dp, end = 10.dp))
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onEmpty) { Text("Empty") }
        }
    }
}

@Composable
private fun BoardCard(
    p: Permanent,
    changed: ColorChanges.Changed?,
    count: Int,
    stats: Stats?,
    effect: EffectSummary,
    canTap: Boolean,
    attachedToName: String?,
    state: GameState,
    showArt: Boolean,
    artFor: ArtLookup,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onExpand: (() -> Unit)?,
    onTap: () -> Unit,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    onLoyalty: (LoyaltyAbility) -> Unit,
    onPump: () -> Unit,
    onLoyaltyChange: (Int) -> Unit,
    onCount: (key: String, label: String, value: Int) -> Unit,
    onCounter: (type: String, delta: Int) -> Unit = { _, _ -> },
) {
    // Framed in its colors now (gold-edged for a legend or commander), dimmer when tapped.
    val frame = ManaFrame.of(p, changed?.colors)
    FramedCard(
        frame = frame,
        shape = CardShape,
        legendary = p.isCommander || p.typeLine.contains("Legendary", true),
        dim = p.tapped,
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = "Card text",
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (showArt) {
                CardThumb(
                    p.name, p.scryfallId, lookup = !p.isToken || p.copyOf != null || p.scryfallId != null, artFor = artFor,
                    modifier = Modifier.rotate(if (p.tapped) -8f else 0f).alpha(if (p.tapped) 0.6f else 1f),
                )
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f).alpha(if (p.tapped) 0.7f else 1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(boardName(p), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (count > 1) Text("×$count", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (p.isCommander) Tag("CMDR", strong = true)
                    if (p.isToken && count == 1) Tag("TOKEN")
                }
                val chips = p.counters.entries.map { "${it.key} ×${it.value}" }
                if (chips.isNotEmpty() || stats?.keywords?.isNotEmpty() == true) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        chips.forEach { Tag(it, strong = true) }
                        stats?.keywords.orEmpty().forEach { Tag(it) }
                    }
                }
                val notes = listOfNotNull(
                    colorChangeNote(changed),
                    when {
                        p.attacking -> if (p.tapped) "Tapped, attacking" else "Attacking"
                        p.attackedThisTurn -> if (p.tapped) "Tapped, attacked" else "Attacked"
                        p.tapped -> "Tapped"
                        else -> null
                    },
                    attachedToName?.let { "On $it" },
                    // Opponents' Auras on it: "Pacifism (Bob's)".
                    Attachments.theirsOn(state, p.id).takeIf { it.isNotEmpty() }?.joinToString(", ") { "${it.name} (${Attachments.ownerName(state, it)}'s)" },
                    Copies.label(p),
                    p.xPaid?.let { "X = $it" },
                    Animate.label(p),
                    if (Faces.canTransform(p) && p.faceIndex == 1) "Transformed" else null,
                    if (p.meldParts.isNotEmpty()) "Melded" else null,
                    if (Faces.isRoom(p)) "${p.unlocked.size} of ${p.faces.size} doors unlocked" else null,
                    if (p.attacking) "Attacking" else null,
                    Goad.describe(state, p),
                    if (p.isCreature && p.sick && !p.attacking && stats?.keywords.orEmpty().none { it.startsWith("Haste", true) }) "Summoning sick" else null,
                    Choices.kind(p)?.let { k -> if (p.chosen.isNullOrBlank()) "Choose a ${k.label}" else "Chosen: ${p.chosen}" },
                    if (p.tempPower != p.nextTurnPower || p.tempToughness != p.nextTurnToughness) "Until end of turn ${signed(p.tempPower - p.nextTurnPower)}/${signed(p.tempToughness - p.nextTurnToughness)}" else null,
                    if (p.nextTurnPower != 0 || p.nextTurnToughness != 0) "Until your next turn ${signed(p.nextTurnPower)}/${signed(p.nextTurnToughness)}" else null,
                )
                if (notes.isNotEmpty()) Text(notes.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, maxLines = 2)
                if (BoardEffects.showsEffect(p)) {
                    (effect.statics.firstOrNull() ?: effect.triggers.firstOrNull() ?: effect.activated.firstOrNull())?.let {
                        ManaText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                effect.affectingLine()?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
                // Creature tokens with more than keywords ("When this token dies, ...") show that text.
                if (p.isToken && p.isCreature && p.copyOf == null) {
                    p.oracleText.orEmpty().split('\n').map { it.trim() }
                        .firstOrNull { it.isNotEmpty() && Keywords.printed(it).isEmpty() }
                        ?.let { ManaText(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                stats?.dynamic?.forEach { c -> CountRow(c, compact = true) { v -> onCount(c.key, c.label, v) } }
                if (!p.isCreature && !Loyalty.isPlaneswalker(p) && !TriggerScanner.isSaga(p)) {
                    CounterKinds.of(p).take(2).forEach { type -> CounterMini(type, p.counters[type] ?: 0) { d -> onCounter(type, d) } }
                }
                if (Loyalty.isPlaneswalker(p)) LoyaltyButtons(p, state, onLoyalty)
                if (onExpand != null) {
                    Text(
                        "Show all $count",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onExpand).padding(vertical = 4.dp),
                    )
                }
            }
            when {
                Loyalty.isPlaneswalker(p) && !p.isCreature -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PtBox("${Loyalty.current(p)}", frame, highlight = true, size = 24)
                        Text("loyalty", style = MaterialTheme.typography.labelSmall)
                    }
                    Column {
                        IconButton(onClick = { onLoyaltyChange(1) }, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.Add, contentDescription = "Add a loyalty counter", modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = { onLoyaltyChange(-1) }, enabled = Loyalty.current(p) > 0, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Remove, contentDescription = "Remove a loyalty counter (damage)", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                p.isCreature -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Pump", onClick = onPump).padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        val buffed = stats != null && (stats.bonuses.isNotEmpty() || p.tempPower != 0 || p.tempToughness != 0 || p.counters.isNotEmpty())
                        PtBox("${stats?.power ?: p.power(0)}/${stats?.toughness ?: p.toughness(0)}", frame, highlight = buffed)
                        if (p.hasVariableBase && !Dynamic.setsBase(p)) Text("set base", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        else Text("pump", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column {
                        IconButton(onClick = onPlus, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.Add, contentDescription = "Add a +1/+1 counter", modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = onMinus, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.Remove, contentDescription = if (p.plusCounters > 0) "Remove a +1/+1 counter" else "Add a -1/-1 counter", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                canTap -> Surface(
                    onClick = onTap,
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                ) {
                    Text(
                        if (p.tapped) "Untap" else "Tap",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

/**
 * "the number of ..." a card counts. Counted for you when the app can see it; otherwise a
 * stepper you set (opponents' graveyards, cards in hand), which the card's P/T follows.
 */
@Composable
private fun CountRow(c: DynamicCount, compact: Boolean, onChange: (Int) -> Unit) {
    if (!c.manual) {
        Text(
            "Counting ${c.value}: ${c.label}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            c.label.replaceFirstChar { it.uppercase() },
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onChange((c.value - 1).coerceAtLeast(0)) }, enabled = c.value > 0, modifier = Modifier.size(if (compact) 34.dp else 44.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Less: ${c.label}", modifier = Modifier.size(18.dp))
        }
        Text("${c.value}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        IconButton(onClick = { onChange(c.value + 1) }, modifier = Modifier.size(if (compact) 34.dp else 44.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "More: ${c.label}", modifier = Modifier.size(18.dp))
        }
    }
}

/** "Charge 2 - +" on an artifact, enchantment, or land row. */
@Composable
private fun CounterMini(type: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${if (type == Counters.PLUS) "+1/+1" else type} counters: $value",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (value > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        IconButton(onClick = { onChange(-1) }, enabled = value > 0, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Remove a $type counter", modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = { onChange(1) }, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "Add a $type counter", modifier = Modifier.size(16.dp))
        }
    }
}

/** Add a counter kind the card doesn't list (shield, stun, oil...). */
@Composable
private fun OtherCounter(p: Permanent, shown: List<String>, onAdd: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("Other counter...") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Counters.COMMON.filter { it !in shown }.forEach { type ->
                DropdownMenuItem(text = { Text(if (type == Counters.PLUS) "+1/+1" else if (type == Counters.MINUS) "-1/-1" else type) }, onClick = { open = false; onAdd(type) })
            }
        }
    }
}

@Composable
private fun Tag(text: String, strong: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
        color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun ManualAnthem(state: GameState, update: Update) {
    var open by remember { mutableStateOf(state.anthemPower != 0 || state.anthemToughness != 0) }
    Column(Modifier.padding(top = 8.dp)) {
        TextButton(onClick = { open = !open }) {
            Text(
                "Extra anthem (manual)" + if (state.anthemPower != 0 || state.anthemToughness != 0) ": ${signed(state.anthemPower)}/${signed(state.anthemToughness)}" else "",
            )
        }
        if (open) {
            Text(
                "Lords, anthems, Auras, and Equipment are read from card text. Use this for anything else.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Row(Modifier.padding(horizontal = 12.dp)) {
                Stepper("P", state.anthemPower, { v -> update(null) { it.copy(anthemPower = v) } }, showSign = true)
                Spacer(Modifier.width(12.dp))
                Stepper("T", state.anthemToughness, { v -> update(null) { it.copy(anthemToughness = v) } }, showSign = true)
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Card sheet
// ---------------------------------------------------------------------------

/**
 * Tap a card: everything you usually do with it in one sheet. Edit everything opens the
 * full editor (abilities, attach, counters of any kind, base P/T, reminders).
 */
@Composable
fun CardSheet(
    p: Permanent,
    state: GameState,
    groupBasics: Boolean,
    update: Update,
    showArt: Boolean,
    artFor: ArtLookup,
    showAsk: Boolean,
    onDismiss: () -> Unit,
    onTap: () -> Unit,
    addCounters: (permanentId: String, type: String, amount: Int, label: String) -> Unit,
    onLoyalty: (LoyaltyAbility) -> Unit,
    onMove: (Zone) -> Unit,
    onTokenCopy: () -> Unit,
    onBecomeCopy: () -> Unit,
    onStopCopying: () -> Unit,
    onPin: () -> Unit,
    onInfo: () -> Unit,
    onEdit: () -> Unit,
    onAsk: () -> Unit,
    onChoose: () -> Unit,
    onPump: () -> Unit,
    onLoyaltyChange: (Int) -> Unit,
    onAbility: (Int) -> Unit = {},
    onTransform: () -> Unit = {},
    onMeld: (String) -> Unit = {},
    onUnlock: (Int) -> Unit = {},
    onAnimate: () -> Unit = {},
    onEndAnimation: () -> Unit = {},
    onMoveGroup: (ids: List<String>, to: Zone) -> Unit = { _, _ -> },
    onPumpGroup: (ids: List<String>) -> Unit = {},
    /** Damage dealt to this creature (enrage); 0 clears what's marked. */
    onDamage: (Int) -> Unit = {},
    /** An opponent goaded it: who. */
    onGoad: () -> Unit = {},
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stats = remember(state) { StaticEffects.compute(state)[p.id] }
    val effect = remember(state, p) { BoardEffects.summarize(p, state) }
    val canTap = Tapping.canTap(p, state)
    var more by remember { mutableStateOf(false) }
    var fullText by remember { mutableStateOf(false) }
    // Identical tokens shown as one card on the board: act on all of them at once.
    val group = remember(state, p, groupBasics) { groupKey(p, groupBasics)?.let { key -> state.battlefield.filter { groupKey(it, groupBasics) == key }.map { it.id } }.orEmpty() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (showArt) CardThumb(p.name, p.scryfallId, lookup = !p.isToken || p.copyOf != null || p.scryfallId != null, artFor = artFor, modifier = Modifier.size(76.dp))
                Column(Modifier.weight(1f)) {
                    Text(boardName(p), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        p.typeLine.replace(" - ", " · ").ifBlank { "Token" } + if (p.isCommander) " · Commander" else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (p.isCreature) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${stats?.power ?: p.power(0)}/${stats?.toughness ?: p.toughness(0)}", style = bigNumberStyle(30), color = MaterialTheme.colorScheme.primary)
                        Text("printed ${p.baseLabel()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (Loyalty.isPlaneswalker(p)) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${Loyalty.current(p)}", style = bigNumberStyle(30), color = MaterialTheme.colorScheme.primary)
                        Text("loyalty", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Where it stands right now.
            val painted = remember(state, p) { ColorChanges.changes(state)[p.id] }
            val status = listOfNotNull(
                colorChangeNote(painted),
                if (p.tapped) "Tapped" else null,
                if (p.attacking) "Attacking" else if (p.attackedThisTurn) "Attacked this turn" else null,
                Goad.describe(state, p),
                if (p.sick && p.isCreature && stats?.keywords.orEmpty().none { Keywords.base(it) == "Haste" }) "Summoning sick" else null,
                if (p.isToken) "Token" else null,
                if (p.isCommander) "Commander" else null,
                Animate.label(p),
                if (Faces.canTransform(p) && p.faceIndex == 1) "Transformed" else null,
                Attachments.hostName(state, p)?.let { "On $it" },
                Attachments.theirsOn(state, p.id).takeIf { it.isNotEmpty() }?.joinToString(", ") { "${it.name} (${Attachments.ownerName(state, it)}'s)" },
                p.atEndStep?.let { "Gone at end step" },
            )
            if (status.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    status.forEach { label -> StatusTag(label, highlight = label == "Attacking" || label == "Summoning sick" || label.startsWith("Goaded")) }
                }
            }
            val keywords = stats?.keywords.orEmpty()
            if (keywords.isNotEmpty()) KeywordChips(keywords)
            // What the card does, up top where you can read it (tap for all of it).
            val text = Choices.text(p)
            if (!text.isNullOrBlank()) {
                ManaText(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (fullText) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .clickable { fullText = !fullText }
                        .padding(10.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canTap) BigAction(if (p.tapped) "Untap" else "Tap", Modifier.weight(1f)) { onTap() }
                if (p.isCreature) {
                    BigAction("+1/+1", Modifier.weight(1f), strong = true) { addCounters(p.id, Counters.PLUS, 1, "${p.name} +1/+1 counter") }
                    BigAction("Pump...", Modifier.weight(1f)) { onPump() }
                }
                BigAction("Copy", Modifier.weight(1f)) { onTokenCopy() }
            }
            if (group.size > 1) {
                Text("All ${group.size} of these", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val anyUntapped = state.battlefield.any { it.id in group && !it.tapped }
                    SmallAction(if (anyUntapped) "Tap all" else "Untap all", Modifier.weight(1f)) {
                        update("${p.name} x${group.size} " + if (anyUntapped) "tapped" else "untapped") { st ->
                            st.copy(battlefield = st.battlefield.map { if (it.id in group) it.copy(tapped = anyUntapped) else it })
                        }
                    }
                    if (p.isCreature) SmallAction("Pump all", Modifier.weight(1f)) { onPumpGroup(group) }
                    SmallAction(
                        when {
                            Combat.indestructible(p, stats) -> "All sacrificed"
                            p.isCreature -> "All die"
                            else -> "All to graveyard"
                        },
                        Modifier.weight(1f),
                        danger = true,
                    ) { onMoveGroup(group, Zone.GRAVEYARD) }
                }
            }

            // The counters that matter for this card: +1/+1, loyalty, lore, and whatever its text uses
            // (charge, oil, quest...) or it already has.
            val counterTypes = when {
                Loyalty.isPlaneswalker(p) -> listOf("Loyalty") + p.counters.keys
                TriggerScanner.isSaga(p) -> listOf("Lore") + p.counters.keys
                p.isCreature -> listOf(Counters.PLUS) + CounterKinds.of(p)
                else -> CounterKinds.of(p)
            }.distinct().take(4)
            counterTypes.forEach { counterType ->
                val value = p.counters[counterType] ?: 0
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$counterType counters", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        if (counterType == "Loyalty") onLoyaltyChange(-1)
                        else update.permanent(p.id, "${p.name} -1 $counterType") { GameRules.addCounter(it, counterType, -1) }
                    }, enabled = value > 0) {
                        Icon(Icons.Filled.Remove, contentDescription = "Remove a $counterType counter")
                    }
                    Text("$value", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                    Surface(onClick = { addCounters(p.id, counterType, 1, "${p.name} +1 $counterType") }, shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, contentDescription = "Add a $counterType counter") }
                    }
                }
            }
            OtherCounter(p, counterTypes) { type -> addCounters(p.id, type, 1, "${p.name} +1 ${type.lowercase()} counter") }
            FaceButtons(p, state, onTransform, onMeld, onUnlock, onAnimate, onEndAnimation)
            AbilityButtons(p, state, onAbility)
            if (Loyalty.isPlaneswalker(p)) {
                // Attacked: take the damage off in one tap. Loyalty can go to 0 (it then goes to the graveyard).
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Damage", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
                    listOf(1, 2, 3, 4, 5).forEach { n ->
                        SmallAction("-$n", Modifier.weight(1f), danger = true) { onLoyaltyChange(-n) }
                    }
                }
                LoyaltyButtons(p, state, onLoyalty)
            }
            if (p.isCreature) {
                // Dealt damage: enrage and "is dealt damage" triggers, and it dies once it's lethal (cleared each turn).
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (p.damage > 0) "Damage ${p.damage}" else "Damage", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
                    listOf(1, 2, 3, 5).forEach { n -> SmallAction("$n", Modifier.weight(1f), danger = true) { onDamage(n) } }
                    if (p.damage > 0) SmallAction("Clear", Modifier.weight(1f)) { onDamage(0) }
                }
                if (Combat.indestructible(p, stats)) {
                    Text("Indestructible: damage and \"destroy\" don't kill it; sacrifice, exile, and 0 toughness do.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                }
            }
            stats?.dynamic?.forEach { c -> CountRow(c, compact = false) { v -> update("${p.name}: ${c.label} = $v") { Dynamic.setManual(it, p.id, c.key, v) } } }

            Choices.kind(p)?.let { k ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Chosen ${k.label}: " + (p.chosen?.ifBlank { null } ?: "none"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onChoose) { Text(if (p.chosen.isNullOrBlank()) "Choose" else "Change") }
                }
            }
            Copies.label(p)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
            effect.affectingLine()?.let { Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
            // Each effect on it, with the layer rule it applied under (tap for the rule).
            stats?.bonuses?.forEach { CitedText(it) }

            HorizontalDivider()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Indestructible: the graveyard is only by sacrifice (or 0 toughness, which the app does on its own).
                SmallAction(
                    when {
                        Combat.indestructible(p, stats) -> "Sacrifice"
                        p.isCreature -> "Dies"
                        else -> "Graveyard"
                    },
                    Modifier.weight(1f),
                    danger = true,
                ) { onMove(Zone.GRAVEYARD) }
                SmallAction("Exile", Modifier.weight(1f)) { onMove(Zone.EXILE) }
                SmallAction("Hand", Modifier.weight(1f)) { onMove(Zone.HAND) }
                Box(Modifier.weight(1f)) {
                    SmallAction("More", Modifier.fillMaxWidth()) { more = true }
                    DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(text = { Text("Library: top") }, onClick = { more = false; onMove(Zone.LIBRARY_TOP) })
                        DropdownMenuItem(text = { Text("Library: bottom") }, onClick = { more = false; onMove(Zone.LIBRARY_BOTTOM) })
                        DropdownMenuItem(text = { Text("Library: shuffle in") }, onClick = { more = false; onMove(Zone.LIBRARY_SHUFFLE) })
                        if (p.isCommander) DropdownMenuItem(text = { Text("Command zone") }, onClick = { more = false; onMove(Zone.COMMAND) })
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Remind me...") }, onClick = { more = false; onPin() })
                        if (p.isCreature) DropdownMenuItem(text = { Text(if (p.goadedBy.isEmpty()) "Goaded by..." else "Goaded by someone else too...") }, onClick = { more = false; onGoad() })
                        if (p.goadedBy.isNotEmpty()) DropdownMenuItem(text = { Text("No longer goaded") }, onClick = { more = false; update("${p.name} no longer goaded") { Goad.clear(it, p.id) } })
                        DropdownMenuItem(text = { Text("Becomes a copy of...") }, onClick = { more = false; onBecomeCopy() })
                        if (p.original != null) DropdownMenuItem(text = { Text("Stop copying (back to ${p.original.name})") }, onClick = { more = false; onStopCopying() })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigAction("Full card text", Modifier.weight(1f), height = 48) { onInfo() }
                BigAction("Edit everything", Modifier.weight(1f), height = 48) { onEdit() }
                if (showAsk) BigAction("Ask", Modifier.weight(0.6f), height = 48) { onAsk() }
            }
        }
    }
}

@Composable
private fun StatusTag(label: String, highlight: Boolean) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (highlight) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlight) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun BigAction(label: String, modifier: Modifier, strong: Boolean = false, height: Int = 60, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(height.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun SmallAction(label: String, modifier: Modifier, danger: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        color = Color.Transparent,
        contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (danger) MaterialTheme.colorScheme.error.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
    ) {
        Box(contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
    }
}
