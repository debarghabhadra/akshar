package com.aksharlens.ui.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ParentCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Shapes
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing
import kotlin.random.Random

/**
 * Grown-up check (TASKS C5): a two-digit sum typed on a keypad. The answer is 11..18, so a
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

@Composable
fun ParentGateScreen(onBack: () -> Unit, onUnlocked: () -> Unit) {
    val gate = remember { ParentGate() }
    var question by remember { mutableStateOf(gate.question) }
    var typed by remember { mutableStateOf("") }
    var missed by remember { mutableStateOf(false) }

    fun refresh() { question = gate.question; typed = gate.typed; missed = gate.misses > 0 }

    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            TopBar(ParentCopy.GATE_TITLE, onBack)
            Column(
                Modifier.fillMaxWidth().weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.StackGap, Alignment.CenterVertically),
            ) {
                Icon(Icons.Filled.Lock, null, tint = AksharColors.Primary, modifier = Modifier.size(32.dp))
                Text(ParentCopy.GATE_HINT, style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = TextAlign.Center)
                Text(question, style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                    repeat(2) { i ->
                        Box(
                            Modifier.size(56.dp).clip(Shapes.Default).background(AksharColors.Surface)
                                .border(if (i == typed.length) 2.dp else 1.dp, if (i == typed.length) AksharColors.Primary else AksharColors.SurfaceBorder, Shapes.Default),
                            contentAlignment = Alignment.Center,
                        ) { Text(typed.getOrNull(i)?.toString() ?: "", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary) }
                    }
                }
                Text(
                    if (missed) ParentCopy.GATE_RETRY else " ",
                    style = AksharType.LabelMd, color = AksharColors.TextSecondary,
                )
            }
            Keypad(
                onDigit = { d -> if (gate.press(d)) onUnlocked() else refresh() },
                onBackspace = { gate.backspace(); refresh() },
            )
        }
    }
}

@Composable
private fun Keypad(onDigit: (Int) -> Unit, onBackspace: () -> Unit) {
    val rows = listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9), listOf(null, 0, -1))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
                row.forEach { key ->
                    val mod = Modifier.weight(1f).height(Sizes.KeypadKey)
                    when (key) {
                        null -> Box(mod)
                        -1 -> Key(mod.semantics { contentDescription = "Delete" }, onBackspace) {
                            Icon(Icons.AutoMirrored.Filled.Backspace, null, tint = AksharColors.TextSecondary)
                        }
                        else -> Key(mod, { onDigit(key) }) { Text("$key", style = AksharType.HeadlineMd, color = AksharColors.TextPrimary) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Key(modifier: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier.clip(Shapes.Default).background(AksharColors.Surface).border(1.dp, AksharColors.SurfaceBorder, Shapes.Default)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
