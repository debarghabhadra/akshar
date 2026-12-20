package com.aksharlens.ui.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController

/**
 * One tap = one step (audit3). A screen's actions only act while that screen is still the top
 * of the back stack: a second tap that lands while the next screen slides in (or the screen is
 * already closing) does nothing, so a double tap never opens a screen twice or pops two screens.
 */
internal object NavTaps {
    fun isTop(currentId: String?, screenId: String): Boolean = currentId == screenId
}

/** Back from the screen [entry]; ignored once that screen is no longer on top. */
internal fun NavHostController.backFrom(entry: NavBackStackEntry): () -> Unit = {
    if (NavTaps.isTop(currentBackStackEntry?.id, entry.id)) popBackStack()
}

/** Opens [route] from the screen [entry], once: never on top of a copy of itself. */
internal fun NavHostController.goFrom(entry: NavBackStackEntry, route: String) {
    if (NavTaps.isTop(currentBackStackEntry?.id, entry.id)) navigate(route) { launchSingleTop = true }
}
