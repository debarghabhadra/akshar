package com.aksharlens.ui.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.data.settings.ParentPassword
import com.aksharlens.data.settings.CodeLockout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ParentCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlin.random.Random

/**
 * The old grown-up check (TASKS C5), no longer on screen: the parent area now asks for a 4-digit
 * code ([CodePad]). Kept, with its tests, so the sum can come back in one line if needed.
 * A two-digit sum typed on a keypad. The answer is 11..18, so a
 * child tapping at random almost never gets in (about 1 in 100). A miss just shows a new sum,
 * with no red and no buzz.
 */
class ParentGate(private val random: Random = Random.Default) {
    var a: Int = 0; private set
    var b: Int = 0; private set
    var typed: String = ""; private set
    var misses: Int = 0; private set

    init { next() }

    val question: String get() = "What is $a + $b?"

    /** Returns true when the gate opens. */
    fun press(digit: Int): Boolean {
        if (typed.length >= 2) return false
        typed += digit
        if (typed.length < 2) return false
        return if (typed.toInt() == a + b) true else { misses++; next(); false }
    }

    fun backspace() { typed = typed.dropLast(1) }

    private fun next() {
        a = random.nextInt(4, 10)               // 4..9
        b = random.nextInt(maxOf(2, 11 - a), 10) // sum is always 11..18 (two digits)
        typed = ""
    }
}

/**
 * The grown-up code pad: pure logic, so it runs in JVM tests. Four digits go in on their own (no
 * Save or Open button). First visit: choose a code, then type it once more. Later: enter it.
 */
class CodePad(private val hasCode: Boolean) {
    enum class Stage { CHOOSE, AGAIN, ENTER }
    sealed interface Result {
        data object None : Result
        data class Save(val code: String) : Result
        data class Check(val code: String) : Result
        data object NotSame : Result
    }

    var stage: Stage = if (hasCode) Stage.ENTER else Stage.CHOOSE; private set
    var typed: String = ""; private set
    private var first = ""

    fun press(digit: Int): Result {
        if (typed.length >= LENGTH || digit !in 0..9) return Result.None
        typed += digit
        if (typed.length < LENGTH) return Result.None
        val code = typed
        typed = ""
        return when (stage) {
            Stage.CHOOSE -> { first = code; stage = Stage.AGAIN; Result.None }
            Stage.AGAIN -> if (code == first) Result.Save(code) else { first = ""; stage = Stage.CHOOSE; Result.NotSame }
            Stage.ENTER -> Result.Check(code)
        }
    }

    fun backspace() { typed = typed.dropLast(1) }

    companion object { const val LENGTH = 4 }
}

/**
 * The parent area's door: a 4-digit code the parent chooses on their first visit, then types each
 * time, on our own number pad in the middle of the screen. Stored only on this phone as a salted
 * hash. A correct code opens the parent area straight away.
 */
@Composable
fun ParentGateScreen(onBack: () -> Unit, onUnlocked: () -> Unit) {
    // The code is asked once per visit: after it is typed, the grown-up area stays open until
    // the app is left (ParentSession.lock in MainActivity.onStop).
    if (ParentSession.isOpen) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onUnlocked() }
        return
    }
    val unlock = { ParentSession.open(); onUnlocked() }
    val settings = LocalSettings.get(LocalContext.current)
    val pad = remember { CodePad(hasCode = settings.parentCode() != null) }
    var typed by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf(pad.stage) }
    var note by remember { mutableStateOf<String?>(null) }
    var showReset by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Hashing (210k PBKDF2 rounds) runs off the main thread; the pad ignores taps meanwhile.
    var busy by remember { mutableStateOf(false) }
    // Wrong-code lockout: seconds left before another code may be typed (CodeLockout).
    var waitLeftMs by remember { mutableStateOf(0L) }
    fun lockLeft() = CodeLockout.remaining(settings.codeFailures(), settings.codeLastFailMs(), System.currentTimeMillis())
    androidx.compose.runtime.LaunchedEffect(Unit) { waitLeftMs = lockLeft() }
    androidx.compose.runtime.LaunchedEffect(waitLeftMs > 0) {
        while (waitLeftMs > 0) { kotlinx.coroutines.delay(1_000); waitLeftMs = lockLeft() }
    }

    fun press(d: Int) {
        if (busy) return
        if (stage == CodePad.Stage.ENTER && waitLeftMs > 0) return
        note = null
        when (val r = pad.press(d)) {
            is CodePad.Result.Save -> {
                busy = true
                scope.launch {
                    val stored = withContext(Dispatchers.Default) { ParentPassword.create(r.code) }
                    settings.setParentCode(stored)
                    settings.resetCodeFailures()
                    DevLog.i("ui", "parent code set")
                    busy = false
                    unlock()
                }
            }
            is CodePad.Result.Check -> {
                busy = true
                scope.launch {
                    val stored = settings.parentCode()
                    val ok = stored != null && withContext(Dispatchers.Default) { ParentPassword.matches(r.code, stored) }
                    if (ok) {
                        settings.resetCodeFailures()
                        // Codes saved with the old, weaker hashing are re-saved with the new one.
                        if (stored != null && ParentPassword.needsUpgrade(stored)) {
                            val upgraded = withContext(Dispatchers.Default) { ParentPassword.create(r.code) }
                            settings.setParentCode(upgraded)
                        }
                        busy = false
                        unlock()
                    } else {
                        DevLog.i("ui", "parent code did not match")
                        settings.recordCodeFailure(System.currentTimeMillis())
                        waitLeftMs = lockLeft()
                        note = ParentCopy.CODE_TRY_AGAIN
                        busy = false
                    }
                }
            }
            CodePad.Result.NotSame -> note = ParentCopy.CODE_NOT_SAME
            CodePad.Result.None -> Unit
        }
        typed = pad.typed
        stage = pad.stage
    }

    AksharScreen {
        Column(Modifier.fillMaxSize()) {
            TopBar(ParentCopy.GATE_TITLE, onBack)
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
            ) {
                Box(Modifier.size(52.dp).clip(Shapes.Full).background(AksharColors.PrimarySoft), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Lock, null, tint = AksharColors.Primary, modifier = Modifier.size(26.dp))
                }
                Text(
                    when (stage) {
                        CodePad.Stage.CHOOSE -> ParentCopy.CODE_CHOOSE
                        CodePad.Stage.AGAIN -> ParentCopy.CODE_AGAIN
                        CodePad.Stage.ENTER -> ParentCopy.CODE_ENTER
                    },
                    style = AksharType.TitleMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Center,
                )
                CodeDots(typed.length)
                val sub = note ?: if (stage == CodePad.Stage.CHOOSE) ParentCopy.CODE_CHOOSE_NOTE else null
                val waitNote = if (stage == CodePad.Stage.ENTER && waitLeftMs > 0)
                    "Please wait a little. Try again in ${(waitLeftMs + 999) / 1000} seconds." else null
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    when {
                        waitNote != null -> GateNote(waitNote)
                        note != null -> GateNote(note!!)
                        sub != null -> Text(sub, style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                    }
                }
                NumberPad(onDigit = ::press, onBackspace = { pad.backspace(); typed = pad.typed })
                if (stage == CodePad.Stage.ENTER) {
                    Box(
                        Modifier.heightIn(min = Spacing.TouchTarget).clickable(role = Role.Button) { showReset = !showReset }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(ParentCopy.CODE_FORGOT, style = AksharType.LabelLg, color = AksharColors.Primary) }
                    if (showReset) Text(ParentCopy.CODE_RESET_HELP, style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Four round dots, filled as digits go in. */
@Composable
private fun CodeDots(filled: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.semantics { contentDescription = "$filled of ${CodePad.LENGTH} digits" },
    ) {
        repeat(CodePad.LENGTH) { i ->
            Box(
                Modifier.size(18.dp).clip(CircleShape)
                    .background(if (i < filled) AksharColors.Primary else AksharColors.Background)
                    .border(2.dp, AksharColors.Primary, CircleShape),
            )
        }
    }
}

/** Phone-style number pad: no system keyboard, so nothing pops up over the screen. */
@Composable
private fun NumberPad(onDigit: (Int) -> Unit, onBackspace: () -> Unit) {
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { k ->
                    when (k) {
                        -1 -> Box(Modifier.size(64.dp))
                        -2 -> Box(
                            Modifier.size(64.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBackspace)
                                .semantics { contentDescription = "Delete" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.AutoMirrored.Filled.Backspace, null, tint = AksharColors.TextSecondary) }
                        else -> Box(
                            Modifier.size(64.dp).clip(CircleShape).background(AksharColors.Surface)
                                .border(1.dp, AksharColors.SurfaceBorder, CircleShape)
                                .clickable(role = Role.Button) { onDigit(k) },
                            contentAlignment = Alignment.Center,
                        ) { Text("$k", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary) }
                    }
                }
            }
        }
    }
}

/** Why the code was not accepted, in a box that is hard to miss (amber, never red). */
@Composable
private fun GateNote(text: String) {
    Box(
        Modifier.clip(Shapes.Md).background(AksharColors.SecondarySoft)
            .border(1.5.dp, AksharColors.Secondary, Shapes.Md).padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) { Text(text, style = AksharType.LabelLg, color = AksharColors.OnSecondarySoft, textAlign = TextAlign.Center) }
}

/** Whether the grown-up code was typed since the app was last left. In memory only. */
object ParentSession {
    @Volatile var isOpen: Boolean = false
        private set
    fun open() { isOpen = true }
    fun lock() { isOpen = false }
}
