package com.aksharlens.ui.teach

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.contracts.ReadAloudOutcome
import com.aksharlens.core.contracts.ReadingEvent
import com.aksharlens.core.contracts.ReadingEventKind
import com.aksharlens.core.di.AppGraph
import com.aksharlens.language.matra.MatraBreakdownCard
import com.aksharlens.ui.components.AksharButton
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.BilingualText
import com.aksharlens.ui.components.ButtonStyle
import com.aksharlens.ui.components.OfflineBadge
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.copy.Say
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.launch
import com.aksharlens.ui.guide.guideTarget

/** Words Ollie asks about: the child's own tricky words in that language first, then friendly everyday ones. */
object TeachWords {
    /** Everyday Class 1 to 3 words, each with a short example sentence that uses it. */
    val EXAMPLES: Map<String, String> = linkedMapOf(
        "किताब" to "मेरी किताब नई है।",
        "पानी" to "मैं पानी पीता हूँ।",
        "मछली" to "मछली पानी में तैरती है।",
        "घर" to "मेरा घर बड़ा है।",
        "कमल" to "तालाब में कमल खिला है।",
        "बादल" to "आसमान में काले बादल हैं।",
        "केला" to "बंदर केला खाता है।",
        "मोर" to "मोर नाच रहा है।",
        "गाय" to "गाय दूध देती है।",
        "बिल्ली" to "बिल्ली दूध पीती है।",
        "तितली" to "तितली फूल पर बैठी है।",
        "पतंग" to "मेरी पतंग ऊँची उड़ी।",
        "सूरज" to "सूरज सुबह निकलता है।",
        "रोटी" to "माँ रोटी बनाती है।",
        "हाथी" to "हाथी बहुत बड़ा होता है।",
        "बंदर" to "बंदर पेड़ पर है।",
        "फूल" to "बगीचे में लाल फूल है।",
        "गेंद" to "राजू गेंद से खेलता है।",
        "नदी" to "नदी में नाव चलती है।",
        "तोता" to "तोता हरा होता है।",
        "घोड़ा" to "घोड़ा तेज़ दौड़ता है।",
        "कुर्सी" to "दादी कुर्सी पर बैठी हैं।",
        "book" to "I read my book.",
        "water" to "I drink water.",
        "fish" to "The fish can swim.",
        "house" to "This is my house.",
        "cat" to "The cat is on the mat.",
        "dog" to "The dog can run.",
        "sun" to "The sun is hot.",
        "tree" to "The bird is in the tree.",
        "ball" to "I kick the ball.",
        "cake" to "We ate a big cake.",
        "bird" to "The bird can fly.",
        "milk" to "I drink milk.",
        "moon" to "The moon is round.",
        "star" to "I see a star.",
        "boat" to "The boat is on the river.",
        "rain" to "The rain is cold.",
        "duck" to "The duck says quack.",
        "kite" to "My kite is red.",
        "apple" to "I eat an apple.",
        "flower" to "The flower is pink.",
        "school" to "I go to school.",
        "mother" to "My mother is kind.",
    )

    private fun isHindi(w: String) = w.any { it in 'ऀ'..'ॿ' }

    val FALLBACK = EXAMPLES.keys.filter(::isHindi)
    val FALLBACK_ENGLISH = EXAMPLES.keys.filterNot(::isHindi)

    fun pick(tricky: List<String>, lang: Lang = Lang.HINDI): List<String> =
        if (lang == Lang.HINDI) {
            (tricky.filter(::isHindi) + FALLBACK).distinct()
        } else {
            (tricky.filter { w -> !isHindi(w) && w.all { it.isLetter() } } + FALLBACK_ENGLISH).distinct()
        }

    /** A short sentence that uses the word, or null for a word Ollie has no example for (e.g. the child's own). */
    fun example(word: String): String? = EXAMPLES[word]

    /**
     * Child-safe mapping. MATCHED and CLOSE (one sound off, e.g. a young voice) both count as
     * "learned"; anything else is "let's listen once more together".
     */
    fun reply(outcome: ReadAloudOutcome?): Say = when (outcome) {
        null -> ChildCopy.teachAsk
        ReadAloudOutcome.MATCHED, ReadAloudOutcome.CLOSE -> ChildCopy.teachLearned
        ReadAloudOutcome.UNAVAILABLE -> ChildCopy.teachNoMic
        else -> ChildCopy.listenAgain
    }

    /**
     * A button's label in the family's language: Hindi only when they chose Hindi alone, so a
     * Hindi-only child is never asked to find an English word ("सुनो" matches Ollie's own line).
     */
    fun label(say: Say, appLang: com.aksharlens.data.settings.AppLanguage): String =
        com.aksharlens.ui.components.bilingualLines(say.en, say.hi, appLang).first

    /**
     * Whether a listen is saved (reading event + skill memory). Only real tries count: a missing
     * microphone or speech model (UNAVAILABLE) or silence (NOTHING_HEARD) says nothing about the
     * child's reading, so it must not show up as a "retry" on the parent pages.
     */
    fun recordsAttempt(outcome: ReadAloudOutcome): Boolean =
        outcome != ReadAloudOutcome.UNAVAILABLE && outcome != ReadAloudOutcome.NOTHING_HEARD

    /** The child read the word (MATCHED or CLOSE): Ollie learned it, so a "Next word" button appears. */
    fun learned(outcome: ReadAloudOutcome?): Boolean =
        outcome == ReadAloudOutcome.MATCHED || outcome == ReadAloudOutcome.CLOSE
}

/**
 * STRETCH, Stitch "read_aloud_teach_ollie" (TASKS C10): Ollie "doesn't know" a tricky word and
 * the child teaches it. Mic -> graph.readAloudChecker (Track B, offline). If offline speech is
 * not available the mic is hidden and "Hear Hint" stays. Never says "wrong".
 */
@Composable
fun TeachOllieScreen(graph: AppGraph, onBack: () -> Unit) {
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    val appLang = com.aksharlens.ui.components.LocalAppLanguage.current
    var lang by remember { mutableStateOf(if (appLang == com.aksharlens.data.settings.AppLanguage.ENGLISH) Lang.ENGLISH else Lang.HINDI) }
    val words = TeachWords.pick(profile?.trickyWords.orEmpty(), lang)
    var index by remember(lang) { mutableIntStateOf(0) }
    val wordText = words[index % words.size]
    val word = remember(wordText) { graph.wordDecoder.decode(wordText) }
    var outcome by remember(wordText) { mutableStateOf<ReadAloudOutcome?>(null) }
    var listening by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    com.aksharlens.ui.practise.CountPracticeTime()
    val micReady = remember(lang) { graph.readAloudChecker.isAvailable(lang) }

    var listenGen by remember { mutableIntStateOf(0) }
    fun listen() {
        if (listening) return // one listen at a time
        listening = true
        val gen = ++listenGen
        scope.launch {
            // Ollie must not hear himself: stop any hint or syllable that is still playing.
            graph.speaker.stop()
            kotlinx.coroutines.delay(200)
            val result = graph.readAloudChecker.check(word.original, lang, maxListenMs = 6_000)
            if (gen != listenGen) return@launch // language or word changed mid-listen: drop the old result
            outcome = result
            listening = false
            if (TeachWords.recordsAttempt(result)) {
                val kind = if (result == ReadAloudOutcome.MATCHED || result == ReadAloudOutcome.CLOSE) ReadingEventKind.READ_ALOUD_MATCHED else ReadingEventKind.READ_ALOUD_RETRY
                graph.profileRepository.recordReadingEvent(ReadingEvent(word.original, word.lang, kind, graph.clock.nowMs()))
                com.aksharlens.data.progress.SkillMemory.get(context).let { m ->
                    com.aksharlens.data.progress.Signals.readAloud(word.original, word.lang, result == ReadAloudOutcome.MATCHED || result == ReadAloudOutcome.CLOSE).forEach { m.record(it.id, it.outcome, it.detail) }
                }
            }
        }
    }
    // Leaving the screen (Back, or the app closing it) stops a listen at once: the mic is released.
    DisposableEffect(Unit) { onDispose { graph.readAloudChecker.cancel() } }
    fun nextWord() { graph.readAloudChecker.cancel(); listenGen++; listening = false; index++ }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listen() else outcome = ReadAloudOutcome.UNAVAILABLE
    }

    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("Teach Ollie", onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OfflineBadge(text = "Offline Mic")
                com.aksharlens.ui.components.ChoiceChip("हिंदी", lang == Lang.HINDI, {
                    graph.readAloudChecker.cancel(); listenGen++; listening = false; outcome = null; lang = Lang.HINDI
                }, style = AksharType.BodyHindi)
                com.aksharlens.ui.components.ChoiceChip("English", lang == Lang.ENGLISH, {
                    graph.readAloudChecker.cancel(); listenGen++; listening = false; outcome = null; lang = Lang.ENGLISH
                })
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OllieSays(if (listening) ChildCopy.teachListening else TeachWords.reply(outcome))
                // Once the child has read the word, a big "Next word" button sits right under Ollie's thanks.
                if (!listening && TeachWords.learned(outcome)) {
                    AksharButton(TeachWords.label(ChildCopy.teachNextWord, appLang), ::nextWord, Modifier.fillMaxWidth(), ButtonStyle.Amber, Icons.Filled.SkipNext)
                }
                AksharCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Text(word.original, style = AksharType.DisplayReading, color = AksharColors.TextPrimary)
                    }
                }
                TeachWords.example(word.original)?.let { sentence ->
                    AksharCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                androidx.compose.material3.Text(TeachWords.label(ChildCopy.teachExample, appLang), style = if (appLang == com.aksharlens.data.settings.AppLanguage.HINDI) AksharType.BodyHindi else AksharType.LabelLg, color = AksharColors.TextSecondary)
                                androidx.compose.material3.Text(sentence, style = if (word.lang == Lang.HINDI) AksharType.BodyHindi.copy(fontSize = AksharType.BodyHindi.fontSize * 1.3f, lineHeight = AksharType.BodyHindi.lineHeight * 1.3f) else AksharType.BodyMd.copy(fontSize = AksharType.BodyMd.fontSize * 1.3f, lineHeight = AksharType.BodyMd.lineHeight * 1.3f), color = AksharColors.TextPrimary)
                            }
                            Box(
                                Modifier.size(Spacing.TouchTarget).clip(CircleShape)
                                    .clickable(role = Role.Button) { graph.speaker.speak(sentence, word.lang) }
                                    .semantics { contentDescription = "Hear the example" },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AksharColors.Primary) }
                        }
                    }
                }
                MatraBreakdownCard(
                    word = word,
                    onSpeakWord = { graph.speaker.speak(word.original, word.lang) },
                    onSpeakGlyph = { graph.speaker.speak(it.text, word.lang) },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                // The guide's spotlight finds this button by its English name in every language.
                AksharButton(TeachWords.label(ChildCopy.teachHearHint, appLang), { graph.speaker.speak(word.original, word.lang) }, Modifier.weight(1f).guideTarget("Hear Hint"), ButtonStyle.Outlined, Icons.AutoMirrored.Filled.VolumeUp)
                if (micReady) {
                    MicButton(enabled = !listening) {
                        val has = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (has) listen() else askMic.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
                AksharButton(
                    TeachWords.label(if (TeachWords.learned(outcome)) ChildCopy.teachNextWord else ChildCopy.teachSkipWord, appLang),
                    ::nextWord,
                    Modifier.weight(1f), ButtonStyle.Outlined, Icons.Filled.SkipNext,
                )
            }
            if (!micReady) BilingualText(ChildCopy.teachNoMic, align = Alignment.CenterHorizontally, color = AksharColors.TextSecondary)
        }
    }
}

@Composable
private fun MicButton(enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(CircleShape).background(AksharColors.PrimarySoft).padding(8.dp)) {
        Box(
            Modifier.guideTarget(com.aksharlens.ui.guide.TARGET_MIC).size(Spacing.PlayButton).clip(CircleShape)
                .background(if (enabled) AksharColors.Primary else AksharColors.TextSecondary)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = "Speak into offline microphone" },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Mic, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(32.dp)) }
    }
}
