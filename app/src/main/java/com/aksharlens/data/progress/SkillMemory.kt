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
    private val dayLog = LinkedHashMap<Long, DayStats>()
    private val _skills = MutableStateFlow<Map<SkillId, SkillState>>(emptyMap())
    val skills: StateFlow<Map<SkillId, SkillState>> = _skills.asStateFlow()
    private val _days = MutableStateFlow<Map<Long, Long>>(emptyMap())
    val days: StateFlow<Map<Long, Long>> = _days.asStateFlow()
    private val _log = MutableStateFlow<Map<Long, DayStats>>(emptyMap())

    /** Tries per day, for the parent report's charts (see [DayStats]). */
    val log: StateFlow<Map<Long, DayStats>> = _log.asStateFlow()
    private var learner = LearnerModel.DEFAULT
    private val _model = MutableStateFlow(LearnerModel.DEFAULT)

    /** The child's learned model (forgetting weights and activity arms), tuned after every answer. */
    val model: StateFlow<LearnerModel> = _model.asStateFlow()
    private val saver = if (saveInline) null else Executors.newSingleThreadExecutor { r -> Thread(r, "akshar-skills").apply { isDaemon = true } }

    init {
        store.read()?.let { text ->
            val file = SkillCodec.decode(text)
            file.skills.forEach { map[it.id] = it }
            dayMs.putAll(file.days)
            dayLog.putAll(file.log)
            learner = file.model
        }
        publish()
    }

    /**
     * Remembers one try and learns from it, in this order:
     *  1. the activity used last time on this item is credited if the child did better now (Thompson arms);
     *  2. the forgetting weights take one SGD step on how well the item was remembered after the gap;
     *  3. mastery (BKT) is updated from today's estimate, with the guess rate from [evidence].
     * [activity] names the lesson activity, so the next try on this item can credit it.
     */
    fun record(id: SkillId, outcome: Outcome, detail: String? = null, evidence: Evidence = Evidence.NONE, activity: String? = null) {
        val t = now()
        synchronized(lock) {
            val s = map[id] ?: SkillState.new(id, t)
            var m = learner
            s.history.lastOrNull()?.let { prev ->
                if (prev.activity != null) m = m.copy(arms = ActivityArms.credit(m.arms, id.kind, prev.activity, ActivityArms.improved(prev.outcome, outcome)))
            }
            m = m.copy(weights = Forgetting.sgd(m.weights, s, t, outcome.value.toDouble()))
            learner = m
            map[id] = SkillRules.update(s, Attempt(t, outcome, detail, activity), evidence, m.weights)
            val day = t / SkillRules.DAY_MS
            val area = map.values.filter { it.id.kind == id.kind }.map { it.strength }.average().toFloat()
            dayLog[day] = (dayLog[day] ?: DayStats()).add(Feature.of(id, activity, detail, evidence).name, outcome, id.kind, area)
        }
        DevLog.d("data", "skill ${id.kind}/${id.key}: $outcome${activity?.let { " [$it]" } ?: ""}${detail?.let { " ($it)" } ?: ""}")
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

    /** Replaces everything with [file] and saves it (Developer mode's practice for screenshots). */
    fun replaceAll(file: SkillFile) {
        synchronized(lock) {
            map.clear(); dayMs.clear(); dayLog.clear()
            file.skills.forEach { map[it.id] = it }
            dayMs.putAll(file.days)
            dayLog.putAll(file.log)
            learner = file.model
        }
        publish(); save()
    }

    fun clear() {
        synchronized(lock) { map.clear(); dayMs.clear(); dayLog.clear(); learner = LearnerModel.DEFAULT }
        publish()
        saver?.execute { store.delete() } ?: store.delete()
    }

    private fun publish() = synchronized(lock) {
        _skills.value = LinkedHashMap(map)
        _days.value = LinkedHashMap(dayMs)
        _log.value = LinkedHashMap(dayLog)
        _model.value = learner
    }

    private fun save() {
        val text = synchronized(lock) { SkillCodec.encode(map.values.toList(), dayMs, learner, dayLog) }
        saver?.execute { store.write(text) } ?: store.write(text)
    }

    companion object {
        @Volatile private var instance: SkillMemory? = null

        fun get(context: Context): SkillMemory = instance ?: synchronized(this) {
            instance ?: SkillMemory(FileSkillStore(File(context.applicationContext.filesDir, "skills.txt"))).also { instance = it }
        }
    }
}

/** Records one signal, with its evidence and activity. */
fun SkillMemory.record(signal: Signal) = record(signal.id, signal.outcome, signal.detail, signal.evidence, signal.activity)

/** Records every signal from one activity. */
fun SkillMemory.recordAll(signals: List<Signal>) = signals.forEach { record(it) }
