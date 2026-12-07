package io.github.m3rcury02.liftlog.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.LoggedSet
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.engine.Step
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.day.LiftModel
import io.github.m3rcury02.liftlog.ui.day.Skips
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** What's typed into a lift's logger but not saved yet. */
data class Draft(val weight: String, val reps: List<String>, val rir: List<String>)

/** Where the cursor should go next: a set's reps, or the weight ([setIndex] = -1). */
data class FocusTarget(val exerciseId: String, val setIndex: Int)

/** A saved set being corrected (DECISIONS D1: tap a saved set to change its weight, reps or RIR). */
data class Correction(
    val exerciseId: String,
    val name: String,
    val dayId: String,
    val setIndex: Int,
    val load: Load,
    val weight: String,
    val reps: String,
    val rir: String,
)

/**
 * The workout screens' state (SPEC 8 screens 1–3). Data comes from the repositories as flows;
 * what's being typed lives here until it's saved.
 */
class WorkoutViewModel(
    private val c: AppContainer,
    private val todayProvider: () -> LocalDate = ::systemToday,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val today = MutableStateFlow(todayProvider())

    /** Sets saved but not yet back from the database, so the screen and the next tap see them at once. */
    private val pending = MutableStateFlow<List<SessionLog>>(emptyList())

    /** Lifts skipped today, "dayId|exerciseId" (DECISIONS P73). Kept in prefs so they survive the process. */
    private val skipped = MutableStateFlow(c.prefs.skipped(today.value.toString()))

    val data: StateFlow<WorkoutData?> =
        combine(
            combine(c.plans.current, c.plans.exercises) { plan, ex -> plan to ex },
            c.log.history,
            c.settings.settings,
            combine(today, skipped) { t, sk -> t to sk },
            pending,
        ) { (plan, ex), history, settings, (t, sk), p ->
            WorkoutData(plan, merge(history, p), settings, t, ex, sk)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Selected tab: a day id, "all", or null for "the next day". */
    var selectedTab by mutableStateOf<String?>(null)
    var openLift by mutableStateOf<String?>(null)
    var focus by mutableStateOf<FocusTarget?>(null)
    var correction by mutableStateOf<Correction?>(null)
    val drafts = mutableStateMapOf<String, Draft>()
    val errors = mutableStateMapOf<String, String>()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    /** Call when the app comes back to the front: the date may have changed. */
    fun refreshToday() {
        val t = todayProvider()
        if (t != today.value) {
            today.value = t
            drafts.clear()
            pending.value = emptyList()
            skipped.value = c.prefs.skipped(t.toString())
        }
    }

    fun currentDayId(d: WorkoutData): String? {
        val plan = d.plan?.plan ?: return null
        val sel = selectedTab
        if (sel != null && (sel == ALL || plan.day(sel) != null)) return sel
        return Order.nextDay(plan.days, d.history, d.today).id
    }

    fun selectTab(id: String) {
        selectedTab = id
        openLift = null
        correction = null
    }

    fun toggleLift(id: String) {
        openLift = if (openLift == id) null else id
    }

    private fun key(dayId: String, exerciseId: String) = "${today.value}|$dayId|$exerciseId"

    /** The draft for a lift, started from today's sets and the suggestion (prototype initDraft). */
    fun draft(dayId: String, lift: LiftModel): Draft {
        val k = key(dayId, lift.id)
        drafts[k]?.let { d ->
            val n = maxOf(lift.eff.sets, lift.logged)
            if (d.reps.size >= n) return d
            return d.copy(
                reps = d.reps + List(n - d.reps.size) { "${defaultReps(lift, d.reps.size + it)}" },
                rir = d.rir + List(n - d.rir.size) { "" },
            )
        }
        val today = lift.suggestion.today
        val n = maxOf(lift.eff.sets, today?.sets?.size ?: 0)
        val w = today?.sets?.lastOrNull()?.weightKg ?: lift.suggestion.suggestedWeight
        val d =
            Draft(
                weight = w?.let { Format.num(it) } ?: if (lift.eff.exercise.load == Load.BODYWEIGHT_PLUS) "0" else "",
                // Filled in with today's aim, so a set done as planned is one tap (DECISIONS P64).
                reps = List(n) { i -> today?.sets?.getOrNull(i)?.reps?.toString() ?: "${defaultReps(lift, i)}" },
                rir = List(n) { i -> today?.sets?.getOrNull(i)?.rir?.toString() ?: "" },
            )
        drafts[k] = d
        return d
    }

    fun editWeight(dayId: String, lift: LiftModel, text: String) {
        val d = draft(dayId, lift)
        drafts[key(dayId, lift.id)] = d.copy(weight = text.filter { it.isDigit() || it == '.' || it == ',' }.take(8))
    }

    fun editReps(dayId: String, lift: LiftModel, i: Int, text: String) {
        val d = draft(dayId, lift)
        drafts[key(dayId, lift.id)] = d.copy(reps = d.reps.toMutableList().also { it[i] = text.filter(Char::isDigit).take(3) })
    }

    fun editRir(dayId: String, lift: LiftModel, i: Int, text: String) {
        val d = draft(dayId, lift)
        drafts[key(dayId, lift.id)] = d.copy(rir = d.rir.toMutableList().also { it[i] = text.filter(Char::isDigit).take(1) })
    }

    /** ± 1 rep on set [i] (the reps stepper), between 1 and 100. */
    fun stepReps(dayId: String, lift: LiftModel, i: Int, dir: Int) {
        val d = draft(dayId, lift)
        val cur = d.reps.getOrNull(i)?.trim()?.toIntOrNull() ?: defaultReps(lift, i)
        drafts[key(dayId, lift.id)] = d.copy(reps = d.reps.toMutableList().also { it[i] = "${(cur + dir).coerceIn(1, 100)}" })
    }

    /** ± 1 on set [i]'s reps spare (RIR), between 0 and 9; starts from the target's low end. */
    fun stepRir(dayId: String, lift: LiftModel, i: Int, dir: Int) {
        val d = draft(dayId, lift)
        val cur = d.rir.getOrNull(i)?.trim()?.toIntOrNull()
        val next = if (cur == null) lift.eff.rir.lo else (cur + dir).coerceIn(0, 9)
        drafts[key(dayId, lift.id)] = d.copy(rir = d.rir.toMutableList().also { it[i] = "$next" })
    }

    /**
     * Whether the logger asks for reps spare (RIR). Until the user picks in Settings, it's on
     * only when the history already has some, so a lifter who logs it keeps it (DECISIONS P64).
     */
    fun trackEffort(): Boolean = c.prefs.trackEffort ?: (data.value?.history?.any { s -> s.sets.any { it.rir != null } } == true)

    /** ± one increment (the stepper). Changes the weight for the next set only (D1). */
    fun stepWeight(dayId: String, lift: LiftModel, dir: Int) {
        val d = draft(dayId, lift)
        val cur = Format.parseWeight(d.weight) ?: 0.0
        val next = maxOf(0.0, cur + dir * lift.eff.exercise.incrementKg)
        drafts[key(dayId, lift.id)] = d.copy(weight = Format.num(next))
    }

    /**
     * "Done" on set [i] (SPEC 8.2): save, start the timer, and move the cursor to the next set,
     * which may be another lift. Sets are logged in order.
     */
    fun setDone(day: DayModel, lift: LiftModel, i: Int) {
        val dayId = day.day.id
        val k = key(dayId, lift.id)
        val d = draft(dayId, lift)
        val ex = lift.eff.exercise

        fun fail(msg: String, target: FocusTarget) {
            errors[k] = msg
            focus = target
        }
        val weight =
            Format.parseWeight(d.weight)
                ?: return fail(
                    when (ex.load) {
                        Load.BODYWEIGHT_PLUS -> "Enter the weight you added, or 0 for bodyweight."
                        Load.ASSISTED -> "Enter the assistance you used, or 0 for none."
                        else -> "Enter the weight you used first."
                    },
                    FocusTarget(lift.id, -1),
                )
        val vals = d.reps.map { it.trim().toIntOrNull() ?: 0 }
        if (vals.getOrElse(i) { 0 } <= 0) return fail("Enter how many reps you did in set ${i + 1}.", FocusTarget(lift.id, i))
        val logged = lift.logged
        for (kk in logged until i) {
            if (vals[kk] <= 0) return fail("Log set ${kk + 1} first.", FocusTarget(lift.id, kk))
        }
        errors.remove(k)
        // Logging a set of a skipped lift means it's being done after all.
        if (lift.skipped) setSkipped(dayId, lift.id, false)
        val t = now()
        val newSets = (logged..i).map { s -> LoggedSet(weight, vals[s], parseRir(d.rir.getOrElse(s) { "" })) }

        // What the history will be once saved, so the next step is right straight away.
        val todayDate = today.value
        val base = data.value?.history.orEmpty()
        val existing = base.lastOrNull { it.exerciseId == lift.id && it.date == todayDate && it.dayId == dayId }
        val updated = SessionLog(lift.id, todayDate, dayId, (existing?.sets.orEmpty().take(logged) + newSets), t)
        pending.value = pending.value.filterNot { it.same(updated) } + updated
        val after = base.filterNot { it.same(updated) } + updated

        viewModelScope.launch {
            val version = data.value?.plan?.versionId
            newSets.forEachIndexed { j, s ->
                c.log.saveSet(lift.id, todayDate, dayId, logged + j, s.weightKg, s.reps, s.rir, t + j, version)
            }
        }

        val next = Order.nextStep(day.day, day.program, todayDate, after, skippedOn(dayId))
        if (next == null) {
            c.timer.skip()
            openLift = null
            focus = null
            _messages.tryEmit("Last set logged. Workout done.")
            return
        }
        c.timer.start(lift.eff.restSec, upNextLabel(next), dayId)
        goTo(next)
    }

    fun upNextLabel(s: Step) = "${s.name} · set ${s.setIndex + 1}"

    private fun skippedOn(dayId: String) = Skips.on(skipped.value, dayId)

    private fun setSkipped(dayId: String, exerciseId: String, on: Boolean) {
        val key = Skips.key(dayId, exerciseId)
        val next = if (on) skipped.value + key else skipped.value - key
        skipped.value = next
        c.prefs.setSkipped(today.value.toString(), next)
    }

    /**
     * "Skip it today" (DECISIONS P73): the machine is taken, it hurts, or time ran out. The lift
     * counts as finished with whatever was logged, so Up next and the rest bar move on. Nothing
     * is written to the history; progression next time looks at the last session as usual.
     */
    fun skipLift(day: DayModel, lift: LiftModel) {
        val dayId = day.day.id
        setSkipped(dayId, lift.id, true)
        errors.remove(key(dayId, lift.id))
        val next = Order.nextStep(day.day, day.program, today.value, data.value?.history.orEmpty(), skippedOn(dayId))
        // A running rest pointed at this lift now points at what really comes next.
        c.timer.state.value?.let { t -> if (t.dayId == null || t.dayId == dayId) c.timer.updateUpNext(next?.let(::upNextLabel)) }
        if (next == null) {
            openLift = null
            focus = null
            _messages.tryEmit("Skipped ${lift.eff.exercise.name}. Workout done.")
        } else {
            _messages.tryEmit("Skipped ${lift.eff.exercise.name} for today")
            goTo(next)
        }
    }

    /** "Do it after all": undo a skip. */
    fun unskipLift(dayId: String, lift: LiftModel) {
        setSkipped(dayId, lift.id, false)
    }

    /**
     * Open the lift and put the cursor on its set. The logger sends it to the weight instead
     * if that's still empty (prototype focusStep).
     */
    fun goTo(step: Step) {
        openLift = step.exerciseId
        focus = FocusTarget(step.exerciseId, step.setIndex)
    }

    fun startCorrection(dayId: String, lift: LiftModel, i: Int) {
        val s = lift.suggestion.today?.sets?.getOrNull(i) ?: return
        correction =
            Correction(
                lift.id,
                lift.eff.exercise.name,
                dayId,
                i,
                lift.eff.exercise.load,
                Format.num(s.weightKg),
                "${s.reps}",
                s.rir?.toString() ?: "",
            )
    }

    /** Save a correction. It keeps the set's time and doesn't restart the timer (SPEC 8.2). */
    fun saveCorrection(c0: Correction): String? {
        val w = Format.parseWeight(c0.weight) ?: return "Enter a weight, or 0."
        val r = c0.reps.trim().toIntOrNull()?.takeIf { it > 0 } ?: return "Enter the reps."
        val todayDate = today.value
        viewModelScope.launch {
            c.log.saveSet(c0.exerciseId, todayDate, c0.dayId, c0.setIndex, w, r, parseRir(c0.rir), now(), data.value?.plan?.versionId)
            _messages.tryEmit("Updated set ${c0.setIndex + 1}")
        }
        pending.value =
            pending.value.map { p ->
                if (p.exerciseId == c0.exerciseId && p.date == todayDate && p.dayId == c0.dayId && c0.setIndex < p.sets.size) {
                    p.copy(sets = p.sets.toMutableList().also { it[c0.setIndex] = LoggedSet(w, r, parseRir(c0.rir)) })
                } else {
                    p
                }
            }
        correction = null
        return null
    }

    /** History edit (SPEC 8.4): replace an entry's sets. */
    fun editEntry(e: SessionLog, sets: List<Triple<Double, Int, Int?>>) {
        dropPending(e.exerciseId, e.date, e.dayId)
        viewModelScope.launch {
            c.log.replaceEntry(e.exerciseId, e.date, e.dayId, sets, now())
            _messages.tryEmit("Updated the entry from ${io.github.m3rcury02.liftlog.engine.Dates.day(e.date, today.value)}")
        }
    }

    /** History delete (SPEC 8.4, DECISIONS P43): a user action, after a second tap. */
    fun deleteEntry(e: SessionLog) {
        dropPending(e.exerciseId, e.date, e.dayId)
        if (e.date == today.value) drafts.remove(key(e.dayId, e.exerciseId))
        viewModelScope.launch {
            c.log.deleteEntry(e.exerciseId, e.date, e.dayId)
            _messages.tryEmit("Deleted the entry from ${io.github.m3rcury02.liftlog.engine.Dates.day(e.date, today.value)}")
        }
    }

    /** Block start and early deload (SPEC 6.4, 8.5). */
    fun saveProgramSettings(s: io.github.m3rcury02.liftlog.engine.ProgramSettings, message: String) {
        viewModelScope.launch {
            c.settings.save(s)
            _messages.tryEmit(message)
        }
    }

    /** Forget optimistic sets for an entry (after it's deleted from history). */
    fun dropPending(exerciseId: String, date: LocalDate, dayId: String) {
        pending.value = pending.value.filterNot { it.exerciseId == exerciseId && it.date == date && it.dayId == dayId }
    }

    fun message(text: String) {
        _messages.tryEmit(text)
    }

    companion object {
        const val ALL = "all"

        private fun SessionLog.same(o: SessionLog) = exerciseId == o.exerciseId && date == o.date && dayId == o.dayId

        /** The database's history, with optimistic entries where the database is still behind. */
        fun merge(db: List<SessionLog>, pending: List<SessionLog>): List<SessionLog> {
            if (pending.isEmpty()) return db
            val ahead = pending.filter { p -> db.none { it.same(p) && it.sets.size >= p.sets.size } }
            if (ahead.isEmpty()) return db
            return (db.filterNot { d -> ahead.any { it.same(d) } } + ahead).sortedWith(io.github.m3rcury02.liftlog.engine.History.order)
        }

        fun parseRir(v: String): Int? = v.trim().toIntOrNull()?.coerceIn(0, 9)

        /** What a set's reps start at: today's aim for that set, else the bottom of the range. */
        fun defaultReps(lift: LiftModel, i: Int): Int = lift.suggestion.aims.getOrNull(i) ?: lift.eff.repMin

        fun systemToday(): LocalDate {
            val j = java.time.LocalDate.now()
            return LocalDate(j.year, j.monthValue, j.dayOfMonth)
        }

        fun factory(c: AppContainer) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = WorkoutViewModel(c) as T
            }
    }
}
