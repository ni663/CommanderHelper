package com.ni83.commander.wear

import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.Checkbox
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.CompactButton
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.input.RemoteInputIntentHelper
import com.ni83.commander.shared.ActionType
import com.ni83.commander.shared.AiAnswer
import com.ni83.commander.shared.ReminderBatch
import com.ni83.commander.shared.WatchAction
import com.ni83.commander.shared.WatchPlayer
import com.ni83.commander.shared.WatchReminder
import com.ni83.commander.shared.WatchSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.sqrt
import kotlin.random.Random

/** The phone theme's main color; set from each snapshot. */
private var Gold by mutableStateOf(Color(0xFFC9A227))
private val Muted = Color(0xFFB0B0B0)
private val Danger = Color(0xFFE5737A)

private fun watchColors() = Colors(
    primary = Gold,
    onPrimary = Color(0xFF1E1B2E),
    secondary = Color(0xFF8FB8DE),
    error = Danger,
)

/** Pixels of bezel or crown scroll per 1 life. Raise it if one bezel click moves more than 1. */
private const val ROTARY_STEP_PX = 48f
/** Flip to -1 if clockwise lowers life on your watch. */
private const val ROTARY_DIRECTION = 1
/** Life changes from the bezel are batched and sent after this pause. */
private const val LIFE_SEND_DELAY_MS = 1200L
/** Watch pages. Phase is first, and only there, while phase tracking is on during your turn. */
private enum class Page { PHASE, LIFE, DAMAGE, TABLE, ACTIONS, DICE }
private const val KEY_QUESTION = "question"

private sealed interface Overlay {
    data object PassTurn : Overlay
    data object VoiceConfirm : Overlay
    data class ConfirmQuestion(val text: String) : Overlay
    data class Answer(val requestId: String, val question: String) : Overlay
}

private fun signed(n: Int) = if (n >= 0) "+$n" else "$n"

@Composable
fun WatchApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by WatchStore.snapshot.collectAsState()
    val answer by WatchStore.answer.collectAsState()
    val reminder by WatchStore.reminder.collectAsState()
    val art by WatchStore.art.collectAsState()
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }

    val send: (WatchAction) -> Unit = { action ->
        scope.launch {
            if (!PhoneLink.send(context, action)) toast = "Phone not connected"
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2500)
            toast = null
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            ?: data?.let { RemoteInput.getResultsFromIntent(it)?.getCharSequence(KEY_QUESTION)?.toString() }
        overlay = if (!spoken.isNullOrBlank()) Overlay.ConfirmQuestion(spoken) else null
    }

    fun startVoice() {
        val speech = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask a rules question")
        try {
            speechLauncher.launch(speech)
        } catch (e: ActivityNotFoundException) {
            // No speech recognizer: fall back to Wear's input picker (voice or keyboard).
            val fallback = RemoteInputIntentHelper.createActionRemoteInputIntent()
            RemoteInputIntentHelper.putRemoteInputsExtra(
                fallback,
                listOf(RemoteInput.Builder(KEY_QUESTION).setLabel("Rules question").build()),
            )
            try {
                speechLauncher.launch(fallback)
            } catch (e2: ActivityNotFoundException) {
                overlay = null
                toast = "No voice input available"
            }
        }
    }

    BackHandler(enabled = overlay != null) { overlay = null }

    val accentArgb = snapshot?.accentArgb ?: 0xFFC9A227
    LaunchedEffect(accentArgb) { Gold = Color(accentArgb) }
    MaterialTheme(colors = watchColors()) {
        Scaffold(timeText = { TimeText() }) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                // Commander art behind everything, dimmed so text stays readable.
                art?.let { bitmap ->
                    val image = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().alpha(0.38f),
                    )
                }
                val s = snapshot
                val shownReminder = reminder
                val o = overlay
                when {
                    shownReminder != null -> ReminderScreen(
                        batch = shownReminder,
                        onProliferate = { send(WatchAction(ActionType.PROLIFERATE)) },
                        onDismiss = {
                            WatchStore.reminder.value = null
                            Notifications.cancelReminder(context)
                        },
                    )
                    o is Overlay.PassTurn && s != null -> EndStepScreen(
                        reminders = s.endStepReminders,
                        onProliferate = { send(WatchAction(ActionType.PROLIFERATE)) },
                        onPass = {
                            send(WatchAction(ActionType.PASS_TURN))
                            overlay = null
                        },
                        onCancel = { overlay = null },
                    )
                    o is Overlay.VoiceConfirm -> ChoiceScreen(
                        title = "Rules question",
                        message = "Ask a rules question by voice? The phone sends it with your board.",
                        primary = "Speak" to { startVoice() },
                        secondary = "Cancel" to { overlay = null },
                    )
                    o is Overlay.ConfirmQuestion -> QuestionConfirmScreen(
                        question = o.text,
                        onSend = {
                            val id = UUID.randomUUID().toString()
                            send(WatchAction(ActionType.ASK, text = o.text, requestId = id))
                            overlay = Overlay.Answer(id, o.text)
                        },
                        onRetry = { startVoice() },
                        onCancel = { overlay = null },
                    )
                    o is Overlay.Answer -> AnswerScreen(
                        question = o.question,
                        answer = answer?.takeIf { it.requestId == o.requestId },
                        onAskAnother = { overlay = Overlay.VoiceConfirm },
                        onDone = { overlay = null },
                    )
                    s == null || !s.active -> NoGameScreen(onAsk = { overlay = Overlay.VoiceConfirm })
                    else -> GamePager(
                        s = s,
                        send = send,
                        onPassTurn = {
                            if (!s.trackPhases && s.endStepReminders.isNotEmpty()) overlay = Overlay.PassTurn
                            else send(WatchAction(ActionType.PASS_TURN))
                        },
                        onAsk = { overlay = Overlay.VoiceConfirm },
                    )
                }

                toast?.let {
                    Text(
                        it,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp)
                            .background(Color(0xDD000000), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Main pages
// ---------------------------------------------------------------------------

@Composable
private fun GamePager(
    s: WatchSnapshot,
    send: (WatchAction) -> Unit,
    onPassTurn: () -> Unit,
    onAsk: () -> Unit,
) {
    val pages = remember(s.trackPhases) {
        (if (s.trackPhases) listOf(Page.PHASE) else emptyList()) +
            listOf(Page.LIFE, Page.DAMAGE, Page.TABLE, Page.ACTIONS, Page.DICE)
    }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    // When your tracked turn starts, jump to the Phase page.
    LaunchedEffect(s.trackPhases) {
        if (s.trackPhases) runCatching { pagerState.scrollToPage(0) }
    }
    val currentPage = pages.getOrNull(pagerState.currentPage)
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { index ->
            when (pages.getOrNull(index)) {
                Page.PHASE -> PhasePage(s, send)
                Page.LIFE -> LifePage(s, send, isCurrent = currentPage == Page.LIFE)
                Page.DAMAGE -> DamagePage(s, send)
                Page.TABLE -> TablePage(s, send)
                Page.ACTIONS -> ActionsPage(s, send, onPassTurn, onAsk)
                Page.DICE -> DicePage(s, send, isCurrent = currentPage == Page.DICE)
                null -> Unit
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            repeat(pages.size) { i ->
                Box(
                    Modifier
                        .size(if (i == pagerState.currentPage) 7.dp else 5.dp)
                        .background(if (i == pagerState.currentPage) Gold else Muted, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun PhasePage(s: WatchSnapshot, send: (WatchAction) -> Unit) {
    val haptics = LocalHapticFeedback.current
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("Your turn", fontSize = 12.sp, color = Gold, fontWeight = FontWeight.SemiBold)
                Text(s.stepName, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                val done = s.stepReminders.count { it.checked }
                if (s.stepReminders.isNotEmpty()) {
                    Text("$done of ${s.stepReminders.size} done", fontSize = 11.sp, color = Muted)
                }
            }
        }
        if (s.stepReminders.isEmpty()) {
            item { Text("Nothing triggers here.", fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center) }
        }
        items(s.stepReminders) { r ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xCC1F1D24), RoundedCornerShape(14.dp))
                    .clickable { send(WatchAction(ActionType.CHECK_REMINDER, text = r.key)) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Checkbox(checked = r.checked)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.source, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r.text, fontSize = 11.sp, color = if (r.checked) Muted else Color.White)
                }
            }
        }
        if (s.stepReminders.any { it.proliferate }) {
            item {
                Chip(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        send(WatchAction(ActionType.PROLIFERATE))
                    },
                    label = { Text("Proliferate") },
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Chip(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    send(WatchAction(ActionType.NEXT_STEP))
                },
                label = { Text("Next: ${s.nextLabel}") },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LifePage(s: WatchSnapshot, send: (WatchAction) -> Unit, isCurrent: Boolean) {
    val me = s.me ?: return
    val haptics = LocalHapticFeedback.current
    val focusRequester = remember { FocusRequester() }
    var pending by remember { mutableIntStateOf(0) }
    var inFlight by remember { mutableIntStateOf(0) }
    var inFlightRev by remember { mutableLongStateOf(0L) }
    var rotary by remember { mutableFloatStateOf(0f) }
    val currentRev by rememberUpdatedState(s.rev)

    // Once a newer snapshot arrives, the phone has applied what we sent.
    LaunchedEffect(s.rev) { if (s.rev != inFlightRev) inFlight = 0 }

    // Batch bezel spins: send one change after a short pause.
    LaunchedEffect(pending) {
        if (pending != 0) {
            delay(LIFE_SEND_DELAY_MS)
            val amount = pending
            send(WatchAction(ActionType.LIFE, amount = amount))
            inFlight += amount
            inFlightRev = currentRev
            pending = 0
        }
    }

    LaunchedEffect(isCurrent) {
        if (isCurrent) runCatching { focusRequester.requestFocus() }
    }

    fun bump(n: Int) {
        pending += n
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val shownLife = me.life + inFlight + pending
    val worstCommander = s.commanderDamageTaken.maxOfOrNull { it.amount } ?: 0
    val ringFraction = (shownLife.coerceIn(0, 40) / 40f)
    val accent = Gold

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { event ->
                rotary += event.verticalScrollPixels * ROTARY_DIRECTION
                val steps = (rotary / ROTARY_STEP_PX).toInt()
                if (steps != 0) {
                    rotary -= steps * ROTARY_STEP_PX
                    bump(steps)
                }
                true
            }
            .focusRequester(focusRequester)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        // Life ring around the edge: full at 40.
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 7.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawArc(color = Color(0xFF2A2633), startAngle = 0f, sweepAngle = 360f, useCenter = false, style = stroke)
            drawArc(color = if (shownLife <= 10) Danger else accent, startAngle = -90f, sweepAngle = 360f * ringFraction, useCenter = false, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                (s.deckName.ifBlank { "Game" }) + " · Turn ${s.turn}",
                fontSize = 12.sp,
                color = if (s.myTurn) Gold else Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 36.dp),
            )
            Text(
                "$shownLife",
                fontSize = 68.sp,
                fontWeight = FontWeight.Bold,
                color = if (shownLife <= 10) Danger else Color.White,
            )
            Text(if (pending != 0) signed(pending) else "Turn the bezel", fontSize = 11.sp, color = if (pending != 0) Gold else Muted)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactButton(onClick = { bump(-1) }, colors = ButtonDefaults.secondaryButtonColors()) { Text("-", fontSize = 18.sp) }
                if (s.canUndo) {
                    CompactButton(onClick = { send(WatchAction(ActionType.UNDO)) }, colors = ButtonDefaults.secondaryButtonColors()) {
                        Text("Undo", fontSize = 9.sp)
                    }
                }
                CompactButton(onClick = { bump(1) }) { Text("+", fontSize = 18.sp) }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatPill("Poison ${me.poison}", danger = me.poison >= 7)
                StatPill("Cmd $worstCommander", danger = worstCommander >= 15)
            }
        }
    }
}

@Composable
private fun StatPill(text: String, danger: Boolean) {
    Text(
        text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (danger) Color(0xFFF2B3B7) else Color.White,
        modifier = Modifier
            .background(if (danger) Color(0xFF3A1E22) else Color(0xFF1E1B24), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun CounterRow(label: String, value: Int, danger: Boolean, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompactButton(onClick = onMinus, colors = ButtonDefaults.secondaryButtonColors()) { Text("-") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, fontSize = 11.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$value", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if (danger) Danger else Color.White)
        }
        CompactButton(onClick = onPlus) { Text("+") }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 13.sp, color = Gold, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun DamagePage(s: WatchSnapshot, send: (WatchAction) -> Unit) {
    val me = s.me ?: return
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Damage taken") }
        item {
            CounterRow(
                label = "Poison",
                value = me.poison,
                danger = me.poison >= 7,
                onMinus = { send(WatchAction(ActionType.POISON, amount = -1)) },
                onPlus = { send(WatchAction(ActionType.POISON, amount = 1)) },
            )
        }
        items(s.commanderDamageTaken) { d ->
            CounterRow(
                label = "${d.label} commander",
                value = d.amount,
                danger = d.amount >= 15,
                onMinus = { send(WatchAction(ActionType.COMMANDER_DAMAGE, amount = -1, sourceId = d.sourceId, index = d.index)) },
                onPlus = { send(WatchAction(ActionType.COMMANDER_DAMAGE, amount = 1, sourceId = d.sourceId, index = d.index)) },
            )
        }
        item {
            Text("Commander damage also lowers your life.", fontSize = 10.sp, color = Muted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TablePage(s: WatchSnapshot, send: (WatchAction) -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Table") }
        items(s.opponents) { o ->
            val tags = listOfNotNull(if (o.seat == s.activeSeat) "turn" else null, if (o.out) "out" else null)
            CounterRow(
                label = o.name + if (tags.isNotEmpty()) " (${tags.joinToString(", ")})" else "",
                value = o.life,
                danger = o.life <= 0,
                onMinus = { send(WatchAction(ActionType.LIFE, amount = -1, playerId = o.id)) },
                onPlus = { send(WatchAction(ActionType.LIFE, amount = 1, playerId = o.id)) },
            )
        }
    }
}

@Composable
private fun ActionsPage(s: WatchSnapshot, send: (WatchAction) -> Unit, onPassTurn: () -> Unit, onAsk: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    fun act(action: WatchAction) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        send(action)
    }
    val endStepCount = s.endStepReminders.size
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Actions") }
        // The four you use most, big enough to hit without looking.
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                ActionTile("Pass turn", if (endStepCount > 0) "$endStepCount at end" else null, primary = true, modifier = Modifier.weight(1f), onClick = onPassTurn)
                ActionTile("Undo", null, enabled = s.canUndo, modifier = Modifier.weight(1f)) { act(WatchAction(ActionType.UNDO)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                ActionTile("Ask", "by voice", modifier = Modifier.weight(1f), onClick = onAsk)
                if (s.showProliferate) {
                    ActionTile("Proliferate", "${s.proliferateTargets} kinds", enabled = s.proliferateTargets > 0, modifier = Modifier.weight(1f)) {
                        act(WatchAction(ActionType.PROLIFERATE))
                    }
                } else {
                    ActionTile("+1/+1", "commander", enabled = s.commanderOnBattlefield, modifier = Modifier.weight(1f)) {
                        act(WatchAction(ActionType.COMMANDER_COUNTER))
                    }
                }
            }
        }
        if (s.showSpells) item {
            // Storm and "whenever an opponent casts": one tap when an opponent casts.
            Chip(
                onClick = { act(WatchAction(ActionType.OPPONENT_CAST)) },
                label = { Text("Opponent cast") },
                secondaryLabel = { Text("Spells: you ${s.spellsCast}, opp. ${s.opponentSpells}") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (s.showProliferate) item {
            Chip(
                onClick = { act(WatchAction(ActionType.COMMANDER_COUNTER)) },
                label = { Text("+1/+1 on commander") },
                enabled = s.commanderOnBattlefield,
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (s.turnReminders.isNotEmpty()) {
            item { SectionTitle("This turn") }
            items(s.turnReminders) { r -> ReminderText(r) }
        }
    }
}

@Composable
private fun ActionTile(label: String, sub: String?, modifier: Modifier, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .height(76.dp)
            .background(
                when {
                    !enabled -> Color(0xFF141217)
                    primary -> Gold
                    else -> Color(0xFF1E1B24)
                },
                RoundedCornerShape(22.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (primary) Color(0xFF17141D) else if (enabled) Color.White else Muted, textAlign = TextAlign.Center, maxLines = 1)
        if (sub != null) Text(sub, fontSize = 10.sp, color = if (primary) Color(0xFF3A3020) else Muted, maxLines = 1)
    }
}

@Composable
private fun DicePage(s: WatchSnapshot, send: (WatchAction) -> Unit, isCurrent: Boolean) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var result by remember { mutableStateOf<String?>(null) }
    var lastKind by remember { mutableStateOf("d20") }
    var firstSeat by remember { mutableStateOf<Int?>(null) }
    val players = (listOfNotNull(s.me) + s.opponents).sortedBy { it.seat }
    val currentPlayers by rememberUpdatedState(players)

    fun roll(kind: String) {
        lastKind = kind
        firstSeat = null
        result = when (kind) {
            "d6" -> "${Random.nextInt(1, 7)}"
            "coin" -> if (Random.nextBoolean()) "Heads" else "Tails"
            "first" -> {
                val pick: WatchPlayer? = currentPlayers.filter { !it.out }.randomOrNull()
                firstSeat = pick?.seat
                pick?.name ?: "?"
            }
            else -> "${Random.nextInt(1, 21)}"
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // Shake to re-roll whatever was rolled last, only while this page is showing.
    DisposableEffect(isCurrent) {
        val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accelerometer = sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var lastShake = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = Triple(event.values[0], event.values[1], event.values[2])
                val force = sqrt(x * x + y * y + z * z)
                val now = System.currentTimeMillis()
                if (force > 25f && now - lastShake > 1200) {
                    lastShake = now
                    roll(lastKind)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (isCurrent && accelerometer != null) {
            sensors?.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose { sensors?.unregisterListener(listener) }
    }

    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Dice") }
        item {
            Text(
                result ?: "Tap or shake",
                fontSize = if (result == null) 16.sp else 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactButton(onClick = { roll("d20") }) { Text("d20", fontSize = 11.sp) }
                CompactButton(onClick = { roll("d6") }) { Text("d6", fontSize = 11.sp) }
                CompactButton(onClick = { roll("coin") }) { Text("Coin", fontSize = 10.sp) }
            }
        }
        item {
            Chip(
                onClick = { roll("first") },
                label = { Text("Who goes first?") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val seat = firstSeat
        if (seat != null) {
            item {
                Chip(
                    onClick = {
                        send(WatchAction(ActionType.SET_ACTIVE, seat = seat))
                        firstSeat = null
                    },
                    label = { Text("Set as first player") },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Full-screen overlays
// ---------------------------------------------------------------------------

@Composable
private fun ReminderText(r: WatchReminder) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        Text(r.source, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Gold)
        Text(r.text, fontSize = 12.sp)
    }
}

@Composable
private fun ReminderScreen(batch: ReminderBatch, onProliferate: () -> Unit, onDismiss: () -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle(batch.title) }
        if (batch.reminders.isEmpty()) {
            item { Text("Your move.", fontSize = 13.sp, textAlign = TextAlign.Center) }
        }
        items(batch.reminders) { r -> ReminderText(r) }
        if (batch.reminders.any { it.proliferate }) {
            item {
                Chip(
                    onClick = {
                        onProliferate()
                        onDismiss()
                    },
                    label = { Text("Proliferate") },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Chip(onClick = onDismiss, label = { Text("OK") }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun EndStepScreen(
    reminders: List<WatchReminder>,
    onProliferate: () -> Unit,
    onPass: () -> Unit,
    onCancel: () -> Unit,
) {
    var proliferated by remember { mutableStateOf(false) }
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("End step") }
        items(reminders) { r -> ReminderText(r) }
        if (reminders.any { it.proliferate }) {
            item {
                Chip(
                    onClick = {
                        onProliferate()
                        proliferated = true
                    },
                    label = { Text(if (proliferated) "Proliferated" else "Proliferate") },
                    enabled = !proliferated,
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Chip(onClick = onPass, label = { Text("Pass turn") }, colors = ChipDefaults.primaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
        item {
            Chip(onClick = onCancel, label = { Text("Not yet") }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ChoiceScreen(
    title: String,
    message: String,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>,
) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle(title) }
        item { Text(message, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp)) }
        item {
            Chip(onClick = primary.second, label = { Text(primary.first) }, colors = ChipDefaults.primaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
        item {
            Chip(onClick = secondary.second, label = { Text(secondary.first) }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun QuestionConfirmScreen(question: String, onSend: () -> Unit, onRetry: () -> Unit, onCancel: () -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Send this?") }
        item { Text("\"$question\"", fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp)) }
        item {
            Chip(onClick = onSend, label = { Text("Send") }, colors = ChipDefaults.primaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
        item {
            Chip(onClick = onRetry, label = { Text("Say it again") }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
        item {
            Chip(onClick = onCancel, label = { Text("Cancel") }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun AnswerScreen(question: String, answer: AiAnswer?, onAskAnother: () -> Unit, onDone: () -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { Text(question, fontSize = 11.sp, color = Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp)) }
        if (answer == null || answer.pending) {
            item { CircularProgressIndicator(modifier = Modifier.size(32.dp)) }
            item { Text("Thinking...", fontSize = 13.sp) }
        } else {
            // One item per paragraph so a long answer scrolls smoothly with the bezel instead of being one giant block.
            val paragraphs = (answer.answer ?: answer.error.orEmpty()).split("\n").map { it.trim() }.filter { it.isNotEmpty() }
            paragraphs.forEach { para ->
                item {
                    Text(
                        para,
                        fontSize = 13.sp,
                        color = if (answer.error != null) Danger else Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            item {
                Chip(onClick = onAskAnother, label = { Text("Ask another") }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            Chip(onClick = onDone, label = { Text("Done") }, colors = ChipDefaults.primaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun NoGameScreen(onAsk: () -> Unit) {
    ScalingLazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Commander") }
        item {
            Text(
                "No game on the phone. Start one in Commander Helper.",
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        item {
            Chip(onClick = onAsk, label = { Text("Rules question") }, colors = ChipDefaults.secondaryChipColors(), modifier = Modifier.fillMaxWidth())
        }
    }
}
