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
import androidx.compose.ui.draw.alpha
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

    /**
     * After the screen is rebuilt (rotation): put back the digits typed so far. The first code of
     * "type it again" is never saved outside memory, so that step starts over from choosing.
     */
    fun restore(savedTyped: String, savedStage: Stage) {
        if (savedStage == Stage.AGAIN || (savedStage == Stage.ENTER) != hasCode) return
        stage = savedStage
        typed = savedTyped.filter { it.isDigit() }.take(LENGTH - 1)
    }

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
    // Typed digits and the stage survive a rotation (the pad itself is rebuilt from them).
    var typed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var stage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(pad.stage) }
    remember { pad.restore(typed, stage); typed = pad.typed; stage = pad.stage; true }
    var note by remember { mutableStateOf<String?>(null) }
    var showReset by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Hashing (210k PBKDF2 rounds) runs off the main thread; the pad ignores taps meanwhile.
    var busy by remember { mutableStateOf(false) }
    // Wrong-code lockout: seconds left before another code may be typed (CodeLockout).
    var waitLeftMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    fun lockLeft() = CodeLockout.remaining(
        settings.codeFailures(), settings.codeLastFailMs(), System.currentTimeMillis(),
        settings.codeLastFailElapsedMs(), android.os.SystemClock.elapsedRealtime(),
    )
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
                    if (stored != null && withContext(Dispatchers.Default) { ParentPassword.matches(r.code, stored) }) {
                        settings.resetCodeFailures()
                        // Codes saved with the old, weaker hashing are re-saved with the new one.
                        if (ParentPassword.needsUpgrade(stored)) {
                            val upgraded = withContext(Dispatchers.Default) { ParentPassword.create(r.code) }
                            settings.setParentCode(upgraded)
                        }
                        busy = false
                        unlock()
                    } else {
                        DevLog.i("ui", "parent code did not match")
                        settings.recordCodeFailure(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime())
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
                    ParentCopy.waitNote(((waitLeftMs + 999) / 1000).toInt()) else null
                Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                    when {
                        waitNote != null -> GateNote(waitNote)
                        note != null -> GateNote(note!!)
                        sub != null -> Text(sub, style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                    }
                }
                NumberPad(onDigit = ::press, onBackspace = { pad.backspace(); typed = pad.typed }, waiting = waitLeftMs > 0)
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
    val digitsLabel = com.aksharlens.ui.components.tr("$filled of ${CodePad.LENGTH} digits")
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.semantics { contentDescription = digitsLabel },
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
private fun NumberPad(onDigit: (Int) -> Unit, onBackspace: () -> Unit, waiting: Boolean = false) {
    val deleteLabel = com.aksharlens.ui.components.tr("Delete")
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(-1, 0, -2))
    // While the code is locked for a short wait, the keys look faded too (audit3), so the pad
    // itself says "not now" instead of seeming to ignore taps.
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.alpha(if (waiting) 0.38f else 1f),
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { k ->
                    when (k) {
                        -1 -> Box(Modifier.size(64.dp))
                        -2 -> Box(
                            Modifier.size(64.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBackspace)
                                .semantics { contentDescription = deleteLabel },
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
