package com.aksharlens.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.aksharlens.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aksharlens.core.contracts.Lang
import com.aksharlens.core.debug.DevLog
import com.aksharlens.core.di.AppGraph
import com.aksharlens.data.settings.LocalSettings
import com.aksharlens.ui.components.AksharCard
import com.aksharlens.ui.components.AksharScreen
import com.aksharlens.ui.components.ChoiceChip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.aksharlens.ui.components.NavRow
import com.aksharlens.ui.components.PillBadge
import com.aksharlens.ui.components.SectionLabel
import com.aksharlens.ui.components.TopBar
import com.aksharlens.ui.theme.AksharColors
import com.aksharlens.ui.theme.AksharType
import com.aksharlens.ui.theme.Spacing

/** How many taps on the version line unlock Developer mode (TASKS C11). */
const val DEV_MODE_TAPS = 7

/** Parent-area settings (TASKS C9): demo safe mode, voice check, Quick Check language. */
@Composable
fun ParentSettingsScreen(graph: AppGraph, onBack: () -> Unit, onDeveloper: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { LocalSettings.get(context) }
    val demo by graph.demoSafeMode.collectAsState()
    val devOn by settings.developerMode.collectAsState()
    // Developer mode (logs, demo recorder, sample practice) exists only in debug builds.
    val debugBuild = remember { com.aksharlens.data.settings.DataWipe.isDebugBuild(context) }
    val dev = devOn && debugBuild
    val lang by settings.defaultLang.collectAsState()
    val appLang by settings.appLanguage.collectAsState()
    val appFont by settings.appFont.collectAsState()
    val hindiFont by settings.hindiFont.collectAsState()
    val roomyHindi by settings.roomyHindi.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun setApp(l: com.aksharlens.data.settings.AppLanguage) {
        settings.setAppLanguage(l)
        scope.launch { graph.profileRepository.observeChild().first()?.let { graph.profileRepository.saveChild(it.copy(languages = l.langs)) } }
    }
    var taps by remember { mutableIntStateOf(0) }
    val guides = remember { com.aksharlens.data.settings.GuideStore.get(context) }
    val guidesOn by guides.enabled.collectAsState()
    var guidesReset by remember { mutableStateOf(false) }

    AksharScreen {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.StackGap),
        ) {
            TopBar("Settings", onBack)

            SectionLabel("Guides")
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SwitchRow(
                        title = "Show guides",
                        detail = "Ollie shows how each feature works the first time it opens. The ? button always shows it again.",
                        checked = guidesOn,
                        onChange = { guides.setEnabled(it); DevLog.i("ui", "guides $it") },
                    )
                    NavRow(
                        if (guidesReset) "Guides will show again" else "Reset all guides",
                        Icons.Filled.Refresh,
                        { guides.resetAll(); guidesReset = true; DevLog.i("ui", "guides reset") },
                    )
                }
            }

            SectionLabel("Voices (offline)")
            // Asking may start the phone's own voice engine as a fallback: never on the main thread (audit3).
            val voicesReady by androidx.compose.runtime.produceState<Map<Lang, Boolean>?>(null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    Lang.entries.associateWith { graph.speaker.isVoiceAvailable(it) }
                }
            }
            AksharCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Lang.entries.forEach { l ->
                        val ok = voicesReady?.get(l) ?: true
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (l == Lang.HINDI) "Hindi voice (hi-IN)" else "English voice (en-IN)", style = AksharType.BodyMd, modifier = Modifier.weight(1f))
                            if (ok) PillBadge("Ready") else PillBadge("Not installed", container = AksharColors.SecondarySoft, content = AksharColors.SoftCoral)
                        }
                    }
                    Text("Voices are built in and work in airplane mode.", style = AksharType.LabelMd, color = AksharColors.TextSecondary)
                }
            }
            NavRow("Open voice settings", Icons.Filled.RecordVoiceOver, {
                try {
                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: ActivityNotFoundException) {
                    DevLog.w("ui", "TTS settings screen not found")
                }
            })

            SectionLabel("Language")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip("English", appLang == com.aksharlens.data.settings.AppLanguage.ENGLISH, { setApp(com.aksharlens.data.settings.AppLanguage.ENGLISH) }, Modifier.weight(1f))
                ChoiceChip("हिंदी", appLang == com.aksharlens.data.settings.AppLanguage.HINDI, { setApp(com.aksharlens.data.settings.AppLanguage.HINDI) }, Modifier.weight(1f), AksharType.BodyHindi)
                ChoiceChip("Both", appLang == com.aksharlens.data.settings.AppLanguage.BOTH || appLang == null, { setApp(com.aksharlens.data.settings.AppLanguage.BOTH) }, Modifier.weight(1f))
            }

            val langsNow = (appLang ?: com.aksharlens.data.settings.AppLanguage.BOTH).langs
            if (Lang.ENGLISH in langsNow) {
                SectionLabel("English letters")
                com.aksharlens.data.settings.AppFont.entries.forEach { f ->
                    com.aksharlens.ui.onboarding.FontCard(f, selected = (appFont ?: com.aksharlens.data.settings.AppFont.LEXEND) == f, onClick = { settings.setAppFont(f) })
                }
            }
            if (Lang.HINDI in langsNow) {
                SectionLabel("Hindi letters")
                com.aksharlens.data.settings.HindiFont.entries.forEach { f ->
                    com.aksharlens.ui.onboarding.HindiFontCard(f, selected = hindiFont == f, onClick = { settings.setHindiFont(f) })
                }
                SwitchRow("Bigger Hindi letters", "Larger letters with more space between lines.", roomyHindi, { settings.setRoomyHindi(it) })
            }

            if (appLang == com.aksharlens.data.settings.AppLanguage.BOTH || appLang == null) SectionLabel("Quick Check starts in")
            if (appLang == com.aksharlens.data.settings.AppLanguage.BOTH || appLang == null) Row(horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap)) {
                ChoiceChip("हिंदी", lang == Lang.HINDI, { settings.setDefaultLang(Lang.HINDI) }, Modifier.weight(1f), AksharType.BodyHindi)
                ChoiceChip("English", lang == Lang.ENGLISH, { settings.setDefaultLang(Lang.ENGLISH) }, Modifier.weight(1f))
            }

            // Demo safe mode is for showing the app without a book; it sits last, not first (audit2).
            SectionLabel("For demos")
            AksharCard(Modifier.fillMaxWidth()) {
                SwitchRow(
                    title = "Demo safe mode",
                    detail = "Live Lens plays a recorded page instead of the camera. The screen says \"Demo\".",
                    checked = demo,
                    onChange = {
                        graph.demoSafeMode.value = it
                        settings.setDemoSafeMode(it)
                        DevLog.i("ui", "demo safe mode $it")
                    },
                )
            }

            if (dev) NavRow("Developer mode", Icons.Filled.Code, onDeveloper)

            Text(
                "Akshar ${versionName(context)} • Offline",
                style = AksharType.LabelSm,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.TouchTarget)
                    .clickable(role = Role.Button) {
                        taps++
                        if (debugBuild && taps >= DEV_MODE_TAPS && !dev) {
                            settings.setDeveloperMode(true)
                            DevLog.i("ui", "developer mode on")
                        }
                    }
            )
            // Free-plan voice audio must credit ElevenLabs where the app is shared (docs/VOICES.md).
            Text(
                "Ollie's voice and the letter sounds were made with ElevenLabs (elevenlabs.io) and play offline.",
                style = AksharType.LabelSm,
                color = AksharColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            // Fonts (OFL), espeak-ng (GPL-3.0), ONNX Runtime (MIT) and the voice notices must ship
            // with the app: the same text as THIRD_PARTY_NOTICES.md, bundled offline.
            var showLicences by remember { mutableStateOf(false) }
            Text(
                "Licences",
                style = AksharType.LabelMd,
                color = AksharColors.Primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.TouchTarget)
                    .clickable(role = Role.Button) { showLicences = true }
                    .wrapContentHeight(Alignment.CenterVertically),
            )
            if (showLicences) LicencesDialog { showLicences = false }
        }
    }
}

@Composable
fun SwitchRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Spacing.TouchTarget).clickable(role = Role.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.ActionGap),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = AksharType.TitleSm, color = AksharColors.TextPrimary)
            if (detail != null) Text(detail, style = AksharType.LabelMd, color = AksharColors.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = AksharColors.Primary,
                checkedThumbColor = AksharColors.OnPrimary,
                uncheckedTrackColor = AksharColors.SurfaceBorder,
                uncheckedThumbColor = AksharColors.Surface,
                uncheckedBorderColor = AksharColors.SurfaceBorder,
            ),
        )
    }
}

private fun versionName(context: android.content.Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""

/** The bundled third-party notices (assets/licences), read off the main thread. Not translated. */
@Composable
private fun LicencesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val lines by androidx.compose.runtime.produceState<List<String>?>(null) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { context.assets.open(LICENCES_ASSET).bufferedReader().use { it.readLines() } }.getOrElse { emptyList() }
        }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        containerColor = AksharColors.Background,
        title = { Text("Licences", style = AksharType.TitleMd) },
        text = {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(lines.orEmpty().size) { i ->
                    androidx.compose.material3.Text(
                        lines.orEmpty()[i].removePrefix("#").removePrefix("#").removePrefix("#").removePrefix("```").trimStart(),
                        style = AksharType.LabelSm,
                        color = AksharColors.TextPrimary,
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onClose) { Text("Close", style = AksharType.LabelLg, color = AksharColors.Primary) }
        },
    )
}

internal const val LICENCES_ASSET = "licences/THIRD_PARTY_NOTICES.md"
