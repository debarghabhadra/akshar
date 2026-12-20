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
import androidx.compose.material.icons.filled.Settings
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
import com.aksharlens.ui.components.OllieSays
import com.aksharlens.ui.components.ShrinkToFit
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.copy.ChildCopy
import com.aksharlens.ui.copy.Say
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing
import kotlinx.coroutines.launch
import com.aksharlens.ui.guide.guideTarget
import com.aksharlens.ui.components.OllieMood

/** Words Ollie asks about: the child's own tricky words in that language first, then friendly everyday ones. */
object TeachWords {
    /** Everyday Class 1 to 3 words, each with a short example sentence that uses it. */
    val EXAMPLES: Map<String, String> = linkedMapOf(
        "किताब" to "मेरी किताब नई है।",
        "पानी" to "हम पानी पीते हैं।",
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

    /** Small, common book words (the tricky words children often meet), with simple sentences. */
    private val MORE: Map<String, String> = mapOf(
        "we" to "We play in the park.", "the" to "The cat is black.", "a" to "I see a dog.",
        "is" to "The sky is blue.", "was" to "It was a sunny day.", "are" to "We are friends.",
        "he" to "He is my brother.", "she" to "She can sing.", "they" to "They go to school.",
        "you" to "You are my friend.", "i" to "I like mangoes.", "it" to "It is a big ball.",
        "my" to "This is my bag.", "me" to "Come with me.", "to" to "We go to the market.",
        "and" to "Ram and Sita play.", "of" to "A cup of milk.", "in" to "The fish is in the pond.",
        "on" to "The book is on the table.", "at" to "Look at the moon.", "for" to "This gift is for you.",
        "with" to "I play with my dog.", "said" to "Ma said, come home.", "have" to "I have a red pen.",
        "has" to "She has a kite.", "do" to "Do you like rice?", "does" to "Does he run fast?",
        "come" to "Come and sit here.", "go" to "Let us go home.", "here" to "Sit here with me.",
        "there" to "The bird is there.", "where" to "Where is my shoe?", "what" to "What is your name?",
        "when" to "When is lunch?", "who" to "Who is at the door?", "why" to "Why is the sky blue?",
        "this" to "This is my house.", "that" to "That is a big tree.", "one" to "I have one pencil.",
        "two" to "I have two hands.", "see" to "I see a rainbow.", "look" to "Look at the bird.",
        "can" to "I can jump high.", "like" to "I like to read.", "play" to "We play after school.",
        "run" to "The dog can run fast.", "jump" to "The frog can jump.", "big" to "The elephant is big.",
        "little" to "The ant is little.", "good" to "You did a good job.", "day" to "Today is a good day.",
        "friend" to "My friend is kind.", "saw" to "I saw a cow.",
        "were" to "We were at home.",
        "because" to "I smiled because I was happy.", "people" to "Many people came.",
        "water" to "I drink water.", "pen" to "I write with a pen.", "bag" to "My bag is red.",
        "red" to "The apple is red.", "blue" to "The sky is blue.", "green" to "The leaf is green.",
        "बस" to "हम बस से स्कूल जाते हैं।", "माँ" to "माँ खाना बनाती है।", "पापा" to "पापा दफ़्तर जाते हैं।",
        "दादी" to "दादी कहानी सुनाती हैं।", "दोस्त" to "मेरा दोस्त अच्छा है।", "स्कूल" to "हम स्कूल जाते हैं।",
        "खाना" to "हम साथ में खाना खाते हैं।", "दूध" to "हम दूध पीते हैं।", "आम" to "आम मीठा है।",
        "पेड़" to "पेड़ पर चिड़िया है।", "चिड़िया" to "चिड़िया गाना गाती है।", "कुत्ता" to "कुत्ता भौंकता है।",
        "बच्चे" to "बच्चे खेल रहे हैं।", "खेल" to "हम खेल खेलते हैं।", "रंग" to "मुझे लाल रंग पसंद है।",
        "चाँद" to "रात को चाँद निकलता है।", "तारा" to "आसमान में तारा चमकता है।", "बारिश" to "बारिश में हम भीगे।",
        "हवा" to "ठंडी हवा चल रही है।", "आसमान" to "आसमान नीला है।", "सेब" to "सेब लाल है।",
        "अनार" to "अनार में लाल दाने हैं।", "इमली" to "इमली खट्टी होती है।", "ईख" to "ईख मीठा होता है।",
        "उल्लू" to "उल्लू रात में जागता है।", "ऊन" to "माँ ऊन से स्वेटर बुनती है।", "एड़ी" to "मेरी एड़ी में चोट लगी।",
        "ऐनक" to "दादा जी ऐनक पहनते हैं।", "ओखली" to "ओखली में मसाला कूटते हैं।", "औरत" to "औरत बाज़ार गई।",
        "कक्षा" to "हमारी कक्षा बड़ी है।", "अध्यापक" to "अध्यापक पढ़ाते हैं।", "छात्र" to "छात्र पढ़ रहे हैं।",
        "पढ़ना" to "मुझे पढ़ना अच्छा लगता है।", "लिखना" to "हम नाम लिखना सीखते हैं।", "शब्द" to "यह एक नया शब्द है।",
    )

    private val ALL_EXAMPLES: Map<String, String> by lazy { MORE + EXAMPLES }

    fun isHindi(w: String) = w.any { it in 'ऀ'..'ॿ' }

    val FALLBACK = EXAMPLES.keys.filter(::isHindi)
    val FALLBACK_ENGLISH = EXAMPLES.keys.filterNot(::isHindi)

    fun pick(tricky: List<String>, lang: Lang = Lang.HINDI): List<String> =
        if (lang == Lang.HINDI) {
            (tricky.filter(::isHindi) + FALLBACK).distinct()
        } else {
            (tricky.filter { w -> !isHindi(w) && w.all { it.isLetter() } } + FALLBACK_ENGLISH).distinct()
        }

    /**
     * A short sentence that uses the word: a written one for everyday words, and for any other
     * word (e.g. a tricky word from the child's own book) a simple frame around it, so every word
     * has an example.
     */
    fun example(word: String): String =
        ALL_EXAMPLES[word] ?: ALL_EXAMPLES[word.lowercase()] ?: if (isHindi(word)) "हम \u201C$word\u201D पढ़ते हैं।" else "We can read the word \u201C$word\u201D."

    /**
     * Where [word] sits in [sentence] (case ignored for English), so the screen can colour it; null when the
     * sentence uses another form of the word. Whole words only: "cat" is not found inside "catch".
     */
    fun highlight(sentence: String, word: String): IntRange? {
        if (word.isBlank()) return null
        val hay = sentence.lowercase()
        val needle = word.lowercase()
        var from = 0
        while (true) {
            val at = hay.indexOf(needle, from)
            if (at < 0) return null
            val end = at + needle.length
            val before = hay.getOrNull(at - 1)
            val after = hay.getOrNull(end)
            fun joins(c: Char?) = c != null && (c.isLetterOrDigit() || c in '\u0900'..'\u0963' || c in '\u0971'..'\u097F')
            if (!joins(before) && !joins(after)) return at until end
            from = at + 1
        }
    }

    /**
     * Hear hint: Ollie says the word slowly, one part at a time, then the whole word ("कि… ता… ब… किताब"),
     * so it does a different job from the speaker button beside the word.
     */
    fun hintParts(syllables: List<String>, word: String): List<String> =
        syllables.filter { it.isNotBlank() }.let { if (it.size > 1) it + word else listOf(word) }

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
    val exampleLabel = com.aksharlens.ui.components.tr("Hear the example")
    val profile by remember { graph.profileRepository.observeProfile() }.collectAsState(initial = null)
    val appLang = com.aksharlens.ui.components.LocalAppLanguage.current
    var lang by remember { mutableStateOf(if (appLang == com.aksharlens.data.settings.AppLanguage.ENGLISH) Lang.ENGLISH else Lang.HINDI) }
    val check by com.aksharlens.ui.practise.rememberPracticeCheck()
    val words = TeachWords.pick(profile?.trickyWords.orEmpty().mapNotNull { w -> check(w, if (TeachWords.isHindi(w)) Lang.HINDI else Lang.ENGLISH) }.distinct(), lang)
    var index by remember(lang) { mutableIntStateOf(0) }
    val wordText = words[index % words.size]
    val word = remember(wordText) { graph.wordDecoder.decode(wordText) }
    var outcome by remember(wordText) { mutableStateOf<ReadAloudOutcome?>(null) }
    var listening by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    com.aksharlens.ui.practise.CountPracticeTime()
    // Checked off the main thread (it reads the APK's asset list and starts loading the model).
    val micReady by androidx.compose.runtime.produceState(false, lang) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { graph.readAloudChecker.isAvailable(lang) }
    }
    // The mic was denied for good: say so and offer the phone's settings (CT-14).
    var micOff by remember { mutableStateOf(false) }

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
    // The speech model is freed too: it holds a lot of native memory and only this screen uses it.
    DisposableEffect(Unit) { onDispose { graph.readAloudChecker.cancel(); graph.readAloudChecker.release() } }
    // Any sound the child asks for stops the mic first, so Ollie never "hears" his own voice.
    fun stopListening() {
        if (!listening) return
        graph.readAloudChecker.cancel(); listenGen++; listening = false
    }
    fun say(text: String) { stopListening(); graph.speaker.speak(text, word.lang) }
    fun nextWord() { graph.readAloudChecker.cancel(); listenGen++; listening = false; index++ }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { micOff = false; listen() } else {
            outcome = ReadAloudOutcome.UNAVAILABLE
            micOff = !com.aksharlens.lens.ui.canAskAgain(context, Manifest.permission.RECORD_AUDIO)
        }
    }

    AksharScreen {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Spacing.StackGap), horizontalAlignment = Alignment.CenterHorizontally) {
            TopBar("Teach Ollie", onBack)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.aksharlens.ui.components.ChoiceChip("हिंदी", lang == Lang.HINDI, {
                    graph.readAloudChecker.cancel(); listenGen++; listening = false; outcome = null; lang = Lang.HINDI
                }, style = AksharType.BodyHindi)
                com.aksharlens.ui.components.ChoiceChip("English", lang == Lang.ENGLISH, {
                    graph.readAloudChecker.cancel(); listenGen++; listening = false; outcome = null; lang = Lang.ENGLISH
                })
            }
            // No scrolling: everything between the language chips and the buttons fits the screen,
            // shrinking a little on small phones.
            ShrinkToFit(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                OllieSays(
                    if (listening) ChildCopy.teachListening else TeachWords.reply(outcome),
                    mood = when {
                        listening -> OllieMood.Listening
                        outcome == ReadAloudOutcome.MATCHED || outcome == ReadAloudOutcome.CLOSE -> OllieMood.Love
                        outcome == null -> OllieMood.Curious
                        else -> OllieMood.Listening
                    },
                )
                // Once the child has read the word, a big "Next word" button sits right under Ollie's thanks.
                if (!listening && TeachWords.learned(outcome)) {
                    AksharButton(TeachWords.label(ChildCopy.teachNextWord, appLang), ::nextWord, Modifier.fillMaxWidth(), ButtonStyle.Amber, Icons.Filled.SkipNext)
                }
                AksharCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Text(word.original, style = AksharType.DisplayReading, color = AksharColors.TextPrimary)
                    }
                }
                TeachWords.example(word.original).let { sentence ->
                    AksharCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                androidx.compose.material3.Text(TeachWords.label(ChildCopy.teachExample, appLang), style = if (appLang == com.aksharlens.data.settings.AppLanguage.HINDI) AksharType.BodyHindi else AksharType.LabelLg, color = AksharColors.TextSecondary)
                                val marked = androidx.compose.ui.text.buildAnnotatedString {
                                    append(sentence)
                                    TeachWords.highlight(sentence, word.original)?.let { r ->
                                        addStyle(androidx.compose.ui.text.SpanStyle(color = AksharColors.Primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, background = AksharColors.PrimarySoft), r.first, r.last + 1)
                                    }
                                }
                                androidx.compose.material3.Text(marked, style = if (word.lang == Lang.HINDI) AksharType.BodyHindi.copy(fontSize = AksharType.BodyHindi.fontSize * 1.3f, lineHeight = AksharType.BodyHindi.lineHeight * 1.3f) else AksharType.BodyMd.copy(fontSize = AksharType.BodyMd.fontSize * 1.3f, lineHeight = AksharType.BodyMd.lineHeight * 1.3f), color = AksharColors.TextPrimary)
                            }
                            Box(
                                Modifier.size(Spacing.TouchTarget).clip(CircleShape)
                                    .clickable(role = Role.Button) { say(sentence) }
                                    .semantics { contentDescription = exampleLabel },
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = AksharColors.Primary) }
                        }
                    }
                }
                MatraBreakdownCard(
                    word = word,
                    onSpeakWord = { say(word.original) },
                    onSpeakGlyph = { say(it.text) },
                )
            }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                // The guide's spotlight finds this button by its English name in every language.
                AksharButton(TeachWords.label(ChildCopy.teachHearHint, appLang), {
                    stopListening()
                    graph.speaker.speakParts(TeachWords.hintParts(word.syllables.map { it.text }, word.original), word.lang, gapMs = 450)
                }, Modifier.weight(1f).guideTarget("Hear Hint"), ButtonStyle.Outlined, Icons.AutoMirrored.Filled.VolumeUp)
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
            if (micReady && micOff) {
                com.aksharlens.ui.components.Text(
                    "The microphone is turned off for Akshar. A grown-up can turn it on in the phone's settings.",
                    style = AksharType.BodyMd, color = AksharColors.TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                AksharButton("Open settings", { com.aksharlens.lens.ui.openAppSettings(context) }, Modifier.fillMaxWidth(), ButtonStyle.Outlined, Icons.Filled.Settings)
            }
        }
    }
}

@Composable
private fun MicButton(enabled: Boolean, onClick: () -> Unit) {
    val micLabel = com.aksharlens.ui.components.tr("Say the word into the microphone")
    Box(Modifier.clip(CircleShape).background(AksharColors.PrimarySoft).padding(8.dp)) {
        Box(
            Modifier.guideTarget(com.aksharlens.ui.guide.TARGET_MIC).size(Spacing.PlayButton).clip(CircleShape)
                .background(if (enabled) AksharColors.Primary else AksharColors.TextSecondary)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = micLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Filled.Mic, null, tint = AksharColors.OnPrimary, modifier = Modifier.size(32.dp)) }
    }
}
