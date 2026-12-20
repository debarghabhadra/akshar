package com.aksharlens.core

/**
 * Closes a native model only when nobody is using it (audit2 CT-04).
 *
 * Readers call [acquire] before a read and [release] after it (or use [use]). [close] marks the
 * model closed at once, so no new read starts, but the model itself is freed only when the last
 * read in flight has finished. Without this, closing a screen while OCR or a handwriting read was
 * still running on another thread could free the model under that read and crash natively.
 */
class InUseCloser(private val free: () -> Unit) {
    private var users = 0
    private var closed = false
    private var freed = false

    /** True if the model may be used now; then [release] must follow. False once closed. */
    @Synchronized
    fun acquire(): Boolean {
        if (closed) return false
        users++
        return true
    }

    fun release() {
        val freeNow = synchronized(this) {
            // Checked before the count changes, so a stray release can never take another
            // reader's place (audit3).
            check(users > 0) { "release without acquire" }
            users--
            shouldFreeLocked()
        }
        if (freeNow) free()
    }

    /** No new reads; frees now if idle, otherwise when the last read releases. */
    fun close() {
        val freeNow = synchronized(this) {
            closed = true
            shouldFreeLocked()
        }
        if (freeNow) free()
    }

    @get:Synchronized
    val isClosed: Boolean get() = closed

    /** Runs [block] while holding the model; null (and [block] not run) once closed. */
    inline fun <T> use(block: () -> T): T? {
        if (!acquire()) return null
        try {
            return block()
        } finally {
            release()
        }
    }

    private fun shouldFreeLocked(): Boolean {
        if (!closed || users > 0 || freed) return false
        freed = true
        return true
    }
}
