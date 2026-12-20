import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// ---- Built-in voices (docs/VOICES.md) ---------------------------------------------------------
// The app never downloads anything (privacy rule). These files are fetched once at BUILD time,
// from the official sherpa-onnx GitHub releases, checked against fixed SHA-256 sums, and cached in
// .voices/ (not committed). With no internet, copy the three files into .voices/ by hand.

data class VoiceDownload(val url: String, val file: String, val sha256: String)

val sherpaOnnxAar = VoiceDownload(
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/sherpa-onnx-1.13.8.aar",
    "sherpa-onnx-1.13.8.aar",
    "633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96",
)
val englishVoice = VoiceDownload(
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-en_US-lessac-medium-int8.tar.bz2",
    "vits-piper-en_US-lessac-medium-int8.tar.bz2",
    "f1c6d0295cf16087b05f80fdca5b44daca5cd78e2c425d419a42ba34929805f9",
)
val hindiVoice = VoiceDownload(
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-hi_IN-rohan-medium-int8.tar.bz2",
    "vits-piper-hi_IN-rohan-medium-int8.tar.bz2",
    "b306822fe16516d3c882e070a7205d781524bd9e8f2d121c3da3e504afe20e05",
)
val voiceDownloads = listOf(sherpaOnnxAar, englishVoice, hindiVoice)

fun voiceFile(name: String): File = rootProject.file(".voices/$name")

fun sha256Of(f: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    f.inputStream().use { input ->
        val buf = ByteArray(1 shl 16)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

val fetchVoices by tasks.registering {
    group = "akshar"
    description = "Fetches the sherpa-onnx AAR and the two Piper voices into .voices/ (build time only)."
    outputs.files(voiceDownloads.map { voiceFile(it.file) })
    doLast {
        for (d in voiceDownloads) {
            val target = voiceFile(d.file)
            if (target.isFile && sha256Of(target) == d.sha256) continue
            target.parentFile.mkdirs()
            val part = File(target.path + ".part")
            logger.lifecycle("Fetching ${d.url}")
            URI(d.url).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            val got = sha256Of(part)
            if (got != d.sha256) {
                part.delete()
                throw GradleException("${d.file}: SHA-256 is $got, expected ${d.sha256}. The upstream file changed; see docs/VOICES.md.")
            }
            if (target.exists()) target.delete()
            check(part.renameTo(target)) { "Could not move ${part.name} into place" }
        }
    }
}

/** Unpacks only what the app needs: two models, their tokens, and English + Hindi espeak-ng-data. */
val prepareVoiceAssets by tasks.registering(Sync::class) {
    group = "akshar"
    description = "Unpacks the built-in voices into build/generated/voiceAssets/tts."
    dependsOn(fetchVoices)
    // Keep in step with NeuralVoices.ESPEAK_FILES (language/speech/NeuralSpeechLogic.kt).
    val espeakFiles = listOf(
        "phontab", "phonindex", "phondata", "intonations",
        "en_dict", "hi_dict",
        "lang/gmw/en", "lang/gmw/en-US", "lang/inc/hi",
    )
    into(layout.buildDirectory.dir("generated/voiceAssets"))
    for ((voice, folder) in listOf(englishVoice to "en", hindiVoice to "hi")) {
        val root = voice.file.removeSuffix(".tar.bz2")
        from(tarTree(resources.bzip2(voiceFile(voice.file)))) {
            include("$root/*.onnx", "$root/tokens.txt", "$root/MODEL_CARD")
            eachFile { path = "tts/$folder/$name" }
            includeEmptyDirs = false
        }
    }
    from(tarTree(resources.bzip2(voiceFile(englishVoice.file)))) {
        val root = englishVoice.file.removeSuffix(".tar.bz2")
        include(espeakFiles.map { "$root/espeak-ng-data/$it" })
        eachFile { path = "tts/espeak-ng-data/" + path.substringAfter("/espeak-ng-data/") }
        includeEmptyDirs = false
    }
    doLast {
        val out = layout.buildDirectory.dir("generated/voiceAssets/tts").get().asFile
        val missing = (listOf("en/en_US-lessac-medium.onnx", "en/tokens.txt", "hi/hi_IN-rohan-medium.onnx", "hi/tokens.txt") +
            espeakFiles.map { "espeak-ng-data/$it" }).filter { !File(out, it).isFile }
        if (missing.isNotEmpty()) throw GradleException("Voice assets missing after unpacking: $missing")
    }
}

// ---- Offline speech recognition models (Vosk, Teach Ollie / Speak Along mic) -------------------
// Same rule as the voices: fetched once at BUILD time from alphacephei.com, checked against fixed
// SHA-256 sums, cached in .voices/ (not committed). Offline: copy the two zips into .voices/ by hand.
val voskHindi = VoiceDownload(
    "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
    "vosk-model-small-hi-0.22.zip",
    "7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48",
)
val voskEnglish = VoiceDownload(
    "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip",
    "vosk-model-small-en-in-0.4.zip",
    "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7",
)
val voskDownloads = listOf(voskHindi, voskEnglish)

val fetchVoskModels by tasks.registering {
    group = "akshar"
    description = "Fetches the Hindi and English Vosk models into .voices/ (build time only)."
    outputs.files(voskDownloads.map { voiceFile(it.file) })
    doLast {
        for (d in voskDownloads) {
            val target = voiceFile(d.file)
            if (target.isFile && sha256Of(target) == d.sha256) continue
            target.parentFile.mkdirs()
            val part = File(target.path + ".part")
            logger.lifecycle("Fetching ${d.url}")
            URI(d.url).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            val got = sha256Of(part)
            if (got != d.sha256) {
                part.delete()
                throw GradleException("${d.file}: SHA-256 is $got, expected ${d.sha256}. The upstream file changed.")
            }
            if (target.exists()) target.delete()
            check(part.renameTo(target)) { "Could not move ${part.name} into place" }
        }
    }
}

/** Unzips the models to build/generated/voskAssets/vosk/{hi,en} and writes vosk/files.txt. */
val prepareVoskAssets by tasks.registering(Sync::class) {
    group = "akshar"
    description = "Unpacks the Vosk models into build/generated/voskAssets/vosk."
    dependsOn(fetchVoskModels)
    into(layout.buildDirectory.dir("generated/voskAssets"))
    for ((model, folder) in listOf(voskHindi to "hi", voskEnglish to "en")) {
        val root = model.file.removeSuffix(".zip")
        from(zipTree(voiceFile(model.file))) {
            include("$root/**")
            eachFile { path = "vosk/$folder/" + path.removePrefix("$root/") }
            includeEmptyDirs = false
        }
    }
    doLast {
        // The checker copies these files out of the APK on first use (VoskReadAloudChecker).
        val base = layout.buildDirectory.dir("generated/voskAssets").get().asFile
        val list = File(base, "vosk").walkTopDown().filter { it.isFile && it.name != "files.txt" }
            .map { it.relativeTo(base).invariantSeparatorsPath }.sorted().toList()
        if (list.none { it.startsWith("vosk/hi/") } || list.none { it.startsWith("vosk/en/") }) {
            throw GradleException("Vosk models missing after unpacking")
        }
        File(base, "vosk/files.txt").writeText(list.joinToString("\n", postfix = "\n"))
    }
}

tasks.named("preBuild") { dependsOn(prepareVoiceAssets, prepareVoskAssets) }

android {
    namespace = "com.aksharlens"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aksharlens"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        // Demo phone is arm64 (iQOO IV2201). Cuts the debug APK roughly in half. See DECISIONS.md.
        ndk { abiFilters += "arm64-v8a" }
    }

    // Team release key (plan task 38). It is NEVER in the repo: put keystore.properties at the repo
    // root (gitignored) with storeFile, storePassword, keyAlias, keyPassword. Without it, release
    // is left UNSIGNED (app-release-unsigned.apk): it is never signed with the public debug key.
    val keystoreProps = rootProject.file("keystore.properties")
    val teamKey = if (keystoreProps.exists()) Properties().apply { keystoreProps.inputStream().use { load(it) } } else null
    signingConfigs {
        if (teamKey != null) {
            create("team") {
                storeFile = rootProject.file(teamKey.getProperty("storeFile"))
                storePassword = teamKey.getProperty("storePassword")
                keyAlias = teamKey.getProperty("keyAlias")
                keyPassword = teamKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Hackathon: keep release unminified so demo builds are predictable.
            isMinifyEnabled = false
            signingConfig = if (teamKey != null) signingConfigs.getByName("team") else null
        }
        // Opt-in smaller APK (assembleSlim): the release build with R8 removing unused code and
        // resources. debug and release are unchanged. Test it on the phone before using it for
        // a demo; app/proguard-slim.pro keeps every library that is reached from native code.
        create("slim") {
            initWith(getByName("release"))
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-slim.pro")
            matchingFallbacks += listOf("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    androidResources {
        // MediaPipe .task and ML Kit models must stay uncompressed so they can be memory-mapped.
        noCompress += listOf("task", "tflite", "onnx")
        // Voice clips and the alphabet bundle are played straight from the APK with openFd().
        noCompress += "mp3"
    }
    testOptions { unitTests.isReturnDefaultValues = true }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
        jniLibs {
            // sherpa-onnx: the Kotlin API only loads libsherpa-onnx-jni.so (+ libonnxruntime.so).
            // The C and C++ API libraries are unused; dropping them saves ~5 MB.
            excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
            // The handwriting reader's ONNX Runtime Java API (1.28.0) and sherpa-onnx both ship
            // libonnxruntime.so (1.28.x, same C API): keep one. OpenCV brings libc++_shared.so.
            pickFirsts += listOf("**/libonnxruntime.so", "**/libc++_shared.so")
            // Store native libraries compressed: the APK is ~40 MB smaller (it is copied to the
            // phone by hand), at the cost of Android unpacking them once at install.
            useLegacyPackaging = true
        }
    }
    // Built-in voices: model files and espeak-ng-data, unpacked by prepareVoiceAssets below.
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/voiceAssets"))
    // Vosk speech recognition models, unpacked by prepareVoskAssets above.
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/voskAssets"))
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    // Track A: vision
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.text.recognition)            // bundled Latin model, works offline
    implementation(libs.mlkit.text.recognition.devanagari) // bundled Devanagari model, works offline
    implementation(libs.mediapipe.tasks.vision)

    // Track C: storage + QR
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.zxing.core)
    implementation(libs.androidx.exifinterface)
    // Offline speech recognition for Teach Ollie (Hindi + English models bundled in assets/vosk).
    implementation(libs.vosk.android)
    // Built-in natural voices (English + Hindi Piper voices on sherpa-onnx). Not on Maven Central,
    // so the release AAR is fetched by fetchVoices and checked by SHA-256. See docs/VOICES.md.
    implementation(files(voiceFile(sherpaOnnxAar.file)).builtBy(fetchVoices))

    implementation(libs.kotlinx.coroutines.android)

    // Handwriting reader for the parent report (data/handwriting, ml/handwriting-ocr): OpenCV for
    // the line finder, TFLite for our line models, ONNX Runtime for PP-OCRv5. All offline.
    implementation(libs.opencv)
    implementation(libs.tensorflow.lite)
    implementation(libs.onnxruntime.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
