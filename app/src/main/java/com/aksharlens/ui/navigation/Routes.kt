package com.aksharlens.ui.navigation

/** All destinations. Owned by Track C; Tracks A/B only provide the composables they own. */
object Routes {
    const val LANGUAGE = "language"              // first launch: English, Hindi or both
    const val FONT = "font"                      // first launch, after the language: letter style
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val LIVE_LENS = "lens"                 // Track A composable
    const val QUICK_CHECK = "quick_check"        // screening game
    const val QUICK_CHECK_DONE = "quick_check_done"
    const val PARENT_GATE = "parent_gate"
    const val PARENT_PROFILE = "parent_profile"
    const val TEACHER_CARD = "teacher_card"
    const val PARENT_SETTINGS = "parent_settings"
    const val DEVELOPER = "developer"           // hidden, behind 7 taps in settings
    const val GAZE_TEST = "gaze_test"           // Developer mode: follow-the-dot gaze test
    const val WRITING_CHECK = "writing_check"   // Developer mode › Writing reader check
    const val TEACH_OLLIE = "teach_ollie"        // stretch
    const val LETTER_TRACE = "letter_trace"      // pitch only
    const val MY_STORY = "my_story"              // pitch only
    const val SILENT_READING = "silent_reading"
    const val PARENT_PROGRESS = "parent_progress"
    const val WRITE_HEAR = "write_hear"          // Write what you hear
    const val WRITING_PHOTO = "writing_photo"    // Check my writing (photo)
    const val TODAY = "today"                    // adaptive "Today with Ollie" lesson
    const val STARS = "stars"                    // the child's night sky (one star per practice day) and sky book
}
