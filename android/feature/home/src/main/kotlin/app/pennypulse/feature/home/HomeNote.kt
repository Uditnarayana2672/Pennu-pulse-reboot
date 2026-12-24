package app.pennypulse.feature.home

import androidx.lifecycle.SavedStateHandle
import app.pennypulse.core.actions.note.NoteAnswer
import app.pennypulse.core.actions.note.SyncDayNote
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.localmodel.ModelAvailability
import app.pennypulse.domain.localmodel.NoteCloudAccess
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.note.NoteQuestion
import app.pennypulse.domain.voice.SpeechUi
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Text or Voice in the note box. */
enum class NoteMode { TEXT, VOICE }

/** A question and the line of the note it is about. */
data class LineQuestion(val line: String, val question: NoteQuestion)

data class NoteUi(
    val text: String = "",
    val mode: NoteMode = NoteMode.TEXT,
    val textModel: ModelAvailability = ModelAvailability.NotOffered,
    val voiceModel: ModelAvailability = ModelAvailability.NotOffered,
    val speech: SpeechUi = SpeechUi.Idle,
    /** The day on screen, and the calendar's today. */
    val day: LocalDate = LocalDate.ofEpochDay(0),
    val today: LocalDate = LocalDate.ofEpochDay(0),
    /** False until the stored note has arrived, so typing can't overwrite it. */
    val loaded: Boolean = true,
    val busy: Boolean = false,
    /** Entries this note has made. */
    val logged: Int = 0,
    val questions: List<LineQuestion> = emptyList(),
    /** The question in the floating window. */
    val open: LineQuestion? = null,
    /** The words just heard were put in the note: check them. */
    val heard: Boolean = false,
    /** Why Penny cloud could not help with a line. */
    val cloud: NoteCloudStop = NoteCloudStop.NONE,
    /** The one-time cloud notice, with its question-log switch, while it waits for an answer. */
    val notice: Boolean? = null,
    /** Penny cloud is in the plan and the person is signed in. */
    val cloudReady: Boolean = true,
    val choosingDay: Boolean = false,
) {
    val voiceReady: Boolean get() = voiceModel == ModelAvailability.Ready

    /** Typing always works (Udit, 22 Dec 2026); Voice needs its model on the phone. */
    val shownMode: NoteMode get() = if (mode == NoteMode.VOICE && voiceReady) NoteMode.VOICE else NoteMode.TEXT

    /** Neither cloud nor a model on the phone can read a note (Udit, 25 Dec 2026). */
    val locked: Boolean get() = !cloudReady && textModel != ModelAvailability.Ready
}

/**
 * The day's note on Home (Udit, 25 Dec 2026): every change is saved at once, and three seconds after typing stops the changed lines
 * are logged. What isn't clear is asked in a floating window.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("TooManyFunctions", "LongParameterList")
internal class DayNoteController(
    private val scope: CoroutineScope,
    private val notes: DayNotes,
    private val sync: SyncDayNote,
    private val consent: CloudConsent,
    private val access: NoteCloudAccess,
    private val clock: Clock,
    private val saved: SavedStateHandle,
    private val report: suspend (HomeEffect) -> Unit,
) {
    private data class Session(
        val mode: NoteMode,
        val reading: Int = 0,
        val heard: Boolean = false,
        val cloud: NoteCloudStop = NoteCloudStop.NONE,
        val notice: Boolean? = null,
        val cloudReady: Boolean = true,
        val open: LineQuestion? = null,
        val choosingDay: Boolean = false,
    )

    private val today = MutableStateFlow(LocalDate.now(clock))

    /** A day chosen from the list; null follows today, so each morning opens a fresh note. */
    private val picked = MutableStateFlow(saved.get<String>(DAY)?.let(LocalDate::parse))

    /** What has been typed since the app opened, ahead of the database. */
    private val typed = MutableStateFlow<Map<LocalDate, String>>(emptyMap())
    private val session = MutableStateFlow(Session(saved.get<String>(MODE)?.let(NoteMode::valueOf) ?: NoteMode.TEXT))
    private val saving = Mutex()
    private var pause: Job? = null
    private var asking: Job? = null

    /** Questions already put in the window once; closing one doesn't bring it back by itself. */
    private val asked = mutableSetOf<LineQuestion>()

    private val day: LocalDate get() = picked.value ?: today.value

    private val stored = combine(picked, today) { p, t -> p ?: t }.flatMapLatest { d -> notes.observe(d) }

    val ui: Flow<NoteUi> = combine(stored, today, typed, session) { note, now, typed, s ->
        val text = typed[note.day] ?: note.text
        val present = text.lines().map { it.trim() }.toSet()
        NoteUi(
            text = text,
            mode = s.mode,
            day = note.day,
            today = now,
            busy = s.reading > 0,
            logged = note.lines.filter { it.text in present }.sumOf { it.records.size },
            questions = note.lines.filter { it.text in present }.flatMap { l -> l.questions.map { LineQuestion(l.text, it) } },
            open = s.open,
            heard = s.heard,
            cloud = s.cloud,
            notice = s.notice,
            cloudReady = s.cloudReady,
            choosingDay = s.choosingDay,
        )
    }

    /** On open and on every return: the calendar may have moved, and a note typed just before closing still has to be logged. */
    fun refresh() {
        today.value = LocalDate.now(clock)
        scope.launch {
            val ready = runCatching { access.available() }.getOrDefault(false)
            session.update { it.copy(cloudReady = ready) }
            runCatching { notes.deleteBefore(today.value.minusDays(DayNotes.DAYS_KEPT)) }
            listOf(today.value.minusDays(1), today.value, day).distinct().forEach { read(it) }
        }
    }

    fun setText(text: String) {
        val on = day
        typed.update { it + (on to text) }
        session.update { it.copy(heard = false, cloud = NoteCloudStop.NONE, notice = null) }
        save(on, text)
        asking?.cancel()
        pause?.cancel()
        pause = scope.launch {
            delay(PAUSE_MS)
            read(on)
        }
    }

    /** Leaving the app: no reason to wait for the pause any longer. */
    fun leave() {
        if (pause?.isActive != true) return
        pause?.cancel()
        read(day)
    }

    fun heard(words: String) {
        val text = (typed.value[day].orEmpty()).trimEnd()
        scope.launch {
            val before = text.ifEmpty { notes.get(day).text.trimEnd() }
            setText(if (before.isEmpty()) words.trim() else "$before\n${words.trim()}")
            setMode(NoteMode.TEXT)
            session.update { it.copy(heard = true) }
        }
    }

    fun setMode(mode: NoteMode) {
        session.update { it.copy(mode = mode) }
        saved[MODE] = mode.name
    }

    fun chooseDay(open: Boolean) = session.update { it.copy(choosingDay = open) }

    fun show(on: LocalDate) {
        leave()
        picked.value = on.takeIf { it != today.value }
        saved[DAY] = picked.value?.toString()
        asking?.cancel()
        session.update { it.copy(choosingDay = false, open = null, cloud = NoteCloudStop.NONE, notice = null) }
        read(on)
    }

    fun setNoticeLog(on: Boolean) = session.update { it.copy(notice = it.notice?.let { on }) }

    fun acceptNotice() {
        val questionLog = session.value.notice ?: return
        session.update { it.copy(notice = null, cloud = NoteCloudStop.NONE) }
        scope.launch {
            consent.accept(questionLog)
            read(day)
        }
    }

    fun declineNotice() = session.update { it.copy(notice = null) }

    fun ask(question: LineQuestion?) {
        asking?.cancel()
        question?.let { asked += it }
        session.update { it.copy(open = question) }
    }

    fun answer(question: LineQuestion, answer: NoteAnswer) {
        val on = day
        session.update { it.copy(open = null) }
        scope.launch {
            if (!sync.answer(on, question.line, question.question, answer)) report(HomeEffect.NoteFailed)
            offer(on)
        }
    }

    /** A line that couldn't be read, written again. */
    fun rewrite(question: LineQuestion, words: String) {
        session.update { it.copy(open = null) }
        scope.launch {
            val text = typed.value[day] ?: notes.get(day).text
            setText(text.lines().joinToString("\n") { if (it.trim() == question.line) words.trim() else it })
        }
    }

    /** The toast's Undo: what was erased goes back into the note and is logged again. */
    fun restore(on: LocalDate, lines: List<String>) {
        scope.launch {
            val text = (typed.value[on] ?: notes.get(on).text).trimEnd()
            val back = (listOf(text) + lines).filter { it.isNotBlank() }.joinToString("\n")
            typed.update { it + (on to back) }
            save(on, back)
            read(on)
        }
    }

    private fun save(on: LocalDate, text: String) {
        scope.launch { saving.withLock { notes.saveText(on, text) } }
    }

    /** Reading is its own job: typing again must not cancel a reading that is under way. */
    private fun read(on: LocalDate) {
        scope.launch {
            saving.withLock { } // the words being read are the saved ones
            session.update { it.copy(reading = it.reading + 1) }
            try {
                val result = sync.sync(on)
                if (result.cloud != NoteCloudStop.NONE && on == day) {
                    val notice = if (result.cloud == NoteCloudStop.NOTICE) consent.questionLog.first() else null
                    session.update { it.copy(cloud = result.cloud, notice = notice) }
                }
                if (result.failed) report(HomeEffect.NoteFailed)
                if (result.removed > 0) report(HomeEffect.Erased(on, result.removed, result.erased))
            } finally {
                session.update { it.copy(reading = it.reading - 1) }
            }
            offer(on)
        }
    }

    /** The next question not yet shown. One about the line still being typed waits a little longer. */
    private suspend fun offer(on: LocalDate) {
        if (on != day) return
        val note = notes.get(on)
        val next = note.lines.flatMap { l -> l.questions.map { LineQuestion(l.text, it) } }.firstOrNull { it !in asked } ?: return
        val stillTyping = !note.text.endsWith("\n") && note.text.trimEnd().lines().lastOrNull()?.trim() == next.line
        asking?.cancel()
        asking = scope.launch {
            if (stillTyping) delay(LAST_LINE_MS)
            if (on != day || session.value.open != null) return@launch
            asked += next
            session.update { it.copy(open = next) }
        }
    }

    private companion object {
        const val DAY = "noteDay"
        const val MODE = "noteMode"

        /** "Three seconds after you stop typing" (Udit, 25 Dec 2026). */
        const val PAUSE_MS = 3_000L
        const val LAST_LINE_MS = 5_000L
    }
}
