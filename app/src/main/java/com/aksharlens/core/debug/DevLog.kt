package com.aksharlens.core.debug

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-app developer log (owned by the integrator). Every track may write to it; Track C shows it
 * in the hidden Developer mode screen (TASKS C11).
 *
 * The demo phone is not connected over USB, so this replaces Logcat for the team.
 * Memory only: the last [CAPACITY] lines, never written to disk or sent anywhere.
 * Never log a child's name. Pure Kotlin so it works in JVM unit tests.
 */
object DevLog {
    enum class Level { DEBUG, INFO, WARN, ERROR }

    data class Entry(val atMs: Long, val level: Level, val tag: String, val message: String)

    const val CAPACITY = 500

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())

    /** Oldest first. */
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    private val _metrics = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Live values such as "lens.fps" -> "28". Last write wins. */
    val metrics: StateFlow<Map<String, String>> = _metrics.asStateFlow()

    fun d(tag: String, message: String) = log(Level.DEBUG, tag, message)
    fun i(tag: String, message: String) = log(Level.INFO, tag, message)
    fun w(tag: String, message: String) = log(Level.WARN, tag, message)
    fun e(tag: String, message: String, error: Throwable? = null) =
        log(Level.ERROR, tag, if (error == null) message else "$message: ${error::class.simpleName}: ${error.message}")

    fun log(level: Level, tag: String, message: String, atMs: Long = System.currentTimeMillis()) {
        val entry = Entry(atMs, level, tag, message)
        _entries.update { old -> if (old.size >= CAPACITY) old.drop(old.size - CAPACITY + 1) + entry else old + entry }
    }

    fun metric(key: String, value: String) {
        _metrics.update { it + (key to value) }
    }

    fun clear() {
        _entries.value = emptyList()
        _metrics.value = emptyMap()
    }
}
