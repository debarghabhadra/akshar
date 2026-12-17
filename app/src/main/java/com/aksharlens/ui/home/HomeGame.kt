package com.aksharlens.ui.home

import com.aksharlens.ui.navigation.Routes

/**
 * The game tiles on Home, in order, two to a row. Home is the only way in to these games (the
 * old Practise hub, "More games", is gone), so every one of them must stay listed here.
 */
enum class HomeGame(val title: String, val route: String) {
    TRACE("Trace letters", Routes.LETTER_TRACE),
    TEACH_OLLIE("Teach Ollie", Routes.TEACH_OLLIE),
    WRITE_HEAR("Write what you hear", Routes.WRITE_HEAR),
    SOUND_GAME("Sound game", Routes.QUICK_CHECK),
    WRITING_PHOTO("Show Ollie my writing", Routes.WRITING_PHOTO),
    SILENT_READING("Silent reading", Routes.SILENT_READING),
}
