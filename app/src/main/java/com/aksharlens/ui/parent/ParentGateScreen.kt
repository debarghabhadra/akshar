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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.debug.DevLog
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.data.settings.ParentPassword
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ParentCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Spacing
import kotlin.random.Random

/**
 * The old grown-up check (TASKS C5), no longer on screen: the parent area now asks for a password
 * ([ParentPassword]). Kept, with its tests, so the sum can come back in one line if needed.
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
 * The parent area's door: a password the parent sets on their first visit, then types each time.
 * Stored only on this phone as a salted hash ([ParentPassword]). Forgotten: "Forgot the password?"
 * explains clearing the app's data.
 */
@Composable
fun ParentGateScreen(onBack: () -> Unit, onUnlocked: () -> Unit) {
    val settings = LocalSettings.get(LocalContext.current)
    var stored by remember { mutableStateOf(settings.parentPassword()) }
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var showReset by remember { mutableStateOf(false) }
    val setting = stored == null

    fun submit() {
        val current = stored
        if (current == null) {
            when (ParentPassword.check(password, again)) {
                ParentPassword.Problem.TOO_SHORT -> note = ParentCopy.PASSWORD_TOO_SHORT
                ParentPassword.Problem.NOT_THE_SAME -> { note = ParentCopy.PASSWORD_NOT_SAME; again = "" }
                null -> {
                    val made = ParentPassword.create(password)
                    settings.setParentPassword(made)
                    stored = made
                    DevLog.i("ui", "parent password set")
                    onUnlocked()
                }
            }
        } else if (ParentPassword.matches(password, current)) {
            onUnlocked()
        } else {
            DevLog.i("ui", "parent password did not match")
            note = ParentCopy.PASSWORD_NO_MATCH
            password = ""
        }
    }

    // imePadding: with the app drawn edge to edge, the keyboard would otherwise cover the button.
    AksharScreen(Modifier.imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar(ParentCopy.GATE_TITLE, onBack)
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
            ) {
                Icon(Icons.Filled.Lock, null, tint = AksharColors.Primary, modifier = Modifier.size(32.dp))
                Text(
                    if (setting) ParentCopy.PASSWORD_SET else ParentCopy.PASSWORD_ENTER,
                    style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center,
                )
                PasswordField(password, { password = it; note = null }, ParentCopy.PASSWORD_LABEL, last = !setting, onDone = ::submit)
                if (setting) PasswordField(again, { again = it; note = null }, ParentCopy.PASSWORD_AGAIN_LABEL, last = true, onDone = ::submit)
                if (setting && note == null) Text(ParentCopy.PASSWORD_TOO_SHORT, style = AksharType.LabelMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                note?.let { GateNote(it) }
                AksharButton(if (setting) ParentCopy.PASSWORD_SAVE else ParentCopy.PASSWORD_OPEN, ::submit, Modifier.fillMaxWidth(), ButtonStyle.Teal)
                if (!setting) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = Spacing.TouchTarget)
                            .clickable(role = Role.Button) { showReset = !showReset },
                        contentAlignment = Alignment.Center,
                    ) { Text(ParentCopy.PASSWORD_FORGOT, style = AksharType.LabelLg, color = AksharColors.Primary) }
                    if (showReset) Text(ParentCopy.PASSWORD_RESET_HELP, style = AksharType.BodyMd, color = AksharColors.TextSecondary)
                }
            }
        }
    }
}

/** Why the password was not accepted, in a box that is hard to miss (amber, never red). */
@Composable
private fun GateNote(text: String) {
    Box(
        Modifier.fillMaxWidth().clip(Shapes.Md).background(AksharColors.SecondarySoft)
            .border(1.5.dp, AksharColors.Secondary, Shapes.Md).padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) { Text(text, style = AksharType.TitleSm, color = AksharColors.OnSecondarySoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, last: Boolean, onDone: () -> Unit) {
    // The name sits above the box, not as the field's floating label: Material animates that label
    // between the theme's bodyLarge (Lexend, em spacing) and bodySmall (sp spacing), and mixing
    // em with sp crashes ("Cannot perform operation for Em and Sp"). Onboarding's field has no label either.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = AksharType.LabelMd, color = AksharColors.TextSecondary, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = AksharType.TitleSm,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = if (last) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            shape = com.aksharlens.ui.theme.Shapes.Default,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AksharColors.Primary,
                unfocusedBorderColor = AksharColors.SurfaceBorder,
                focusedContainerColor = AksharColors.Surface,
                unfocusedContainerColor = AksharColors.Surface,
                cursorColor = AksharColors.Primary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
