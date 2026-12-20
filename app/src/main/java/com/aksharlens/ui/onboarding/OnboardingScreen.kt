package com.aksharlens.ui.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.ChildProfile
import com.aksharlens.core.di.AppGraph
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.BilingualText
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.ChoiceChip
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.Ollie
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.SectionLabel
import com.aksharlens.ui.components.StepProgress
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Motion
import com.aksharlens.ui.theme.Sizes
import com.aksharlens.ui.theme.Spacing
import com.aksharlens.ui.theme.motionMs
import com.aksharlens.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import com.aksharlens.ui.components.OllieMood

/** Pure form rules for step 2, unit-tested. */
object OnboardingForm {
    val AGES = 5..10
    val CLASSES = listOf("Class 1", "Class 2", "Class 3", "Class 4", "Class 5")
    const val MAX_NAME = 20

    fun cleanName(raw: String): String = raw.replace(Regex("[^\\p{L}\\p{M} '-]"), "").trimStart().take(MAX_NAME)
    fun canContinue(name: String, age: Int?): Boolean = name.isNotBlank() && age != null
}

/**
 * TASKS C2. Three short steps: meet Ollie, child's first name + age (a grown-up fills it in),
 * stand setup tip. Saves the ChildProfile locally; the next launch goes straight to Home.
 */
@Composable
fun OnboardingScreen(graph: AppGraph, onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var missingHint by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf<Int?>(null) }
    var classLabel by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val reduced = rememberReducedMotion()

    AksharScreen(Modifier.imePadding()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
            StepProgress((step + 1) / 3f, Modifier.fillMaxWidth())
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn(tween(motionMs(Motion.PopoverEnter, reduced))) togetherWith fadeOut(tween(motionMs(Motion.PopoverExit, reduced))) },
                modifier = Modifier.weight(1f),
                label = "onboardingStep",
            ) { s ->
                when (s) {
                    0 -> MeetOllie()
                    1 -> NameAndAge(name, { name = OnboardingForm.cleanName(it) }, age, { age = it }, classLabel, { classLabel = it })
                    else -> StandTip()
                }
            }
            // One button under the other, full width: the main one first, Back below it.
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                when (step) {
                    0 -> AksharButton("Let's start", { step = 1 }, Modifier.fillMaxWidth())
                    1 -> {
                        // Tapping Next with a missing name or age says what is missing instead of doing nothing.
                        if (missingHint && !OnboardingForm.canContinue(name, age)) {
                            Text("Please fill in a name and age to go on.", style = AksharType.LabelMd, color = AksharColors.SoftCoral, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        }
                        AksharButton(
                            "Next",
                            { if (OnboardingForm.canContinue(name, age)) step = 2 else missingHint = true },
                            Modifier.fillMaxWidth(),
                            if (OnboardingForm.canContinue(name, age)) ButtonStyle.Amber else ButtonStyle.Outlined,
                        )
                    }
                    else -> AksharButton("Start reading", {
                        val a = age ?: return@AksharButton
                        scope.launch {
                            graph.profileRepository.saveChild(ChildProfile(firstName = name.trim(), age = a, classLabel = classLabel, languages = (com.aksharlens.data.settings.LocalSettings.get(graph.app).appLanguage.value ?: com.aksharlens.data.settings.AppLanguage.BOTH).langs))
                            onDone()
                        }
                    }, Modifier.fillMaxWidth())
                }
                if (step > 0) AksharButton("Back", { step-- }, Modifier.fillMaxWidth(), ButtonStyle.Outlined)
            }
        }
    }
}

@Composable
private fun MeetOllie() {
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Ollie(size = Sizes.OllieLg)
        Text("Welcome to Akshar", style = AksharType.HeadlineLg, color = AksharColors.TextPrimary)
        BilingualText(ChildCopy.meetOllie, align = Alignment.CenterHorizontally, color = AksharColors.TextSecondary)
        OfflineBadge(text = "Works offline • Nothing leaves this phone")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NameAndAge(
    name: String, onName: (String) -> Unit,
    age: Int?, onAge: (Int) -> Unit,
    classLabel: String?, onClass: (String?) -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
        OllieSays(ChildCopy.askName, mood = OllieMood.Curious)
        Text("A grown-up can fill this in.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        SectionLabel("Child's first name")
        OutlinedTextField(
            value = name,
            onValueChange = onName,
            singleLine = true,
            textStyle = AksharType.TitleSm,
            placeholder = { Text("First name", style = AksharType.BodyMd, color = AksharColors.TextSecondary) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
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
        SectionLabel("Age")
        // Two even rows of three, so no age is left alone on a second line.
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
            OnboardingForm.AGES.chunked(3).forEach { rowAges ->
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap), modifier = Modifier.fillMaxWidth()) {
                    rowAges.forEach { a -> ChoiceChip("$a", age == a, { onAge(a) }, Modifier.weight(1f)) }
                }
            }
        }
        SectionLabel("Class (optional)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.ChipGap), verticalArrangement = Arrangement.spacedBy(Spacing.ChipGap)) {
            OnboardingForm.CLASSES.forEach { c -> ChoiceChip(c, classLabel == c, { onClass(if (classLabel == c) null else c) }, style = AksharType.LabelLg) }
        }
        Text("Only the first name is kept, on this phone.", style = AksharType.LabelSm, color = AksharColors.TextSecondary)
    }
}

@Composable
private fun StandTip() {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Spacing.StackGap, Alignment.CenterVertically),
    ) {
        OllieSays(ChildCopy.standTip, mood = OllieMood.Idea)
        AksharCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.StackGap)) {
                TipRow(Icons.Filled.PhoneAndroid, "Put the phone on a stand, about one ruler (30 cm) above the book.")
                TipRow(Icons.AutoMirrored.Filled.MenuBook, "Open the book flat under the phone, in good light.")
                TipRow(Icons.Filled.TouchApp, "Point just under a word and rest your finger to hear it.")
            }
        }
    }
}

@Composable
private fun TipRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
        Box(Modifier.size(Spacing.TouchTarget).clip(CircleShape).background(AksharColors.PrimarySoft), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = AksharColors.Primary)
        }
        Text(text, style = AksharType.BodyMd, color = AksharColors.TextPrimary, textAlign = TextAlign.Start, modifier = Modifier.padding(end = 4.dp))
    }
}
