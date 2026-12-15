package com.aksharlens.data.progress

import android.content.Context
import com.aksharlens.core.debug.DevLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.Executors

/** Where the skill memory is kept. The file version writes to private app storage. */
interface SkillStore {
    fun read(): String?
    fun write(text: String)
    fun delete()
}

class FileSkillStore(private val file: File) : SkillStore {
    override fun read(): String? = runCatching { if (file.exists()) file.readText() else null }.getOrNull()
    override fun write(text: String) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        }.onFailure { DevLog.w("data", "skill memory not saved: ${it.message}") }
    }
    override fun delete() { file.delete() }
}

/**
 * The child's skill memory. Thread-safe; saves in the background after each change.
 * Snapshot for the UI in [skills]; practice minutes per day in [days].
 */
class SkillMemory(
    private val store: SkillStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val saveInline: Boolean = false,
) {
    private val lock = Any()
    private val map = LinkedHashMap<SkillId, SkillState>()
    private val dayMs = LinkedHashMap<Long, Long>()
    private val _skills = MutableStateFlow<Map<SkillId, SkillState>>(emptyMap())
    val skills: StateFlow<Map<SkillId, SkillState>> = _skills.asStateFlow()
    private val _days = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val days: StateFlow<Map<Long, Long>> = _days.asStateFlow()
    private val saver = if (saveInline) null else Executors.newSingleThreadExecutor { r -> Thread(r, "akshar-skills").apply { isDaemon = true } }

    init {
        store.read()?.let { text ->
            val (s, d) = SkillCodec.decode(text)
            s.forEach { map[it.id] = it }
            dayMs.putAll(d)
        }
        publish()
    }

    fun record(id: SkillId, outcome: Outcome, detail: String? = null) {
        val t = now()
        synchronized(lock) {
            val s = map[id] ?: SkillState.new(id, t)
            map[id] = SkillRules.update(s, Attempt(t, outcome, detail))
        }
        DevLog.d("data", "skill ${id.kind}/${id.key}: $outcome${detail?.let { " ($it)" } ?: ""}")
        publish(); save()
    }

    /** Adds practice time to today (shown to parents as days and minutes this week). */
    fun addPractice(ms: Long) {
        if (ms <= 0) return
        val day = now() / SkillRules.DAY_MS
        synchronized(lock) { dayMs[day] = (dayMs[day] ?: 0L) + ms.coerceAtMost(30 * 60_000L) }
        publish(); save()
    }

    fun get(id: SkillId): SkillState? = synchronized(lock) { map[id] }

    fun clear() {
        synchronized(lock) { map.clear(); dayMs.clear() }
        publish()
        saver?.execute { store.delete() } ?: store.delete()
    }

    private fun publish() = synchronized(lock) {
        _skills.value = LinkedHashMap(map)
        _days.value = LinkedHashMap(dayMs)
    }

    private fun save() {
        val text = synchronized(lock) { SkillCodec.encode(map.values.toList(), dayMs) }
        saver?.execute { store.write(text) } ?: store.write(text)
    }

    companion object {
        @Volatile private var instance: SkillMemory? = null

        fun get(context: Context): SkillMemory = instance ?: synchronized(this) {
            instance ?: SkillMemory(FileSkillStore(File(context.applicationContext.filesDir, "skills.txt"))).also { instance = it }
        }
    }
}

/** Records every signal from one activity. */
fun SkillMemory.recordAll(signals: List<Signal>) = signals.forEach { record(it.id, it.outcome, it.detail) }
