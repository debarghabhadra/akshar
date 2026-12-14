package com.aksharlens.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Spacing tokens from design.md (px -> dp 1:1 for the 390dp-wide reference viewport). */
object Spacing {
    val ChipGap = 8.dp
    val ActionGap = 12.dp
    val GridGap = 14.dp
    val StackGap = 16.dp
    val CardPadding = 16.dp
    val ScreenPadding = 20.dp
    val CardPaddingLg = 20.dp
    val TouchTarget = 48.dp
    val AnswerCardHeight = 84.dp
    val PlayButton = 72.dp
    val ReadingColumnMax = 480.dp
    val LensSpotlightHeight = 72.dp
}

/** Fixed component sizes from design.md / Stitch. */
object Sizes {
    val IconSm = 16.dp
    val IconMd = 24.dp
    val Illustration = 48.dp       // answer-card picture
    val Avatar = 44.dp             // profile header avatar
    val OllieSm = 52.dp            // lens peek
    val OllieMd = 64.dp            // speech-bubble bar
    val OllieLg = 120.dp           // celebration / onboarding
    val Qr = 160.dp                // teacher QR card (design.md)
    val QrLarge = 220.dp           // teacher view
    val QrEmblem = 34.dp           // owl in the middle of the QR
    val KeypadKey = 64.dp          // parent gate number keys
    val ChoiceChip = 56.dp         // age / class chips in onboarding
    val ProgressBar = 8.dp
}

object Shapes {
    val Sm = RoundedCornerShape(12.dp)     // syllable blocks, QR frame
    val Default = RoundedCornerShape(14.dp) // buttons
    val Md = RoundedCornerShape(16.dp)     // speech bubbles
    val Lg = RoundedCornerShape(20.dp)     // cards, popovers
    val Full = RoundedCornerShape(50)      // pills, circular controls
}

/** Motion tokens (ms). Calm, no loops, nothing longer than 400 ms. */
object Motion {
    const val StateChange = 120
    const val RipplePulse = 400
    const val PopoverEnter = 220
    const val PopoverExit = 150
    /** Selected answer card stays teal this long, then the same "Nice listening!" for every answer. */
    const val AnswerHold = 700
    /** Upper limit for any animation (child-safe rule 6). */
    const val Max = 400
}
