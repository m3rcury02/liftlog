package io.github.m3rcury02.liftlog.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.SavedPlan
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.engine.LoggedSet
import io.github.m3rcury02.liftlog.engine.Order
import io.github.m3rcury02.liftlog.engine.SessionLog
import io.github.m3rcury02.liftlog.engine.Step
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.ui.day.DayModel
import io.github.m3rcury02.liftlog.ui.day.LiftModel
import io.github.m3rcury02.liftlog.ui.day.WorkoutData
import io.github.m3rcury02.liftlog.ui.plan.PlanSwitch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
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
    val planId: Long?,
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

    val data: StateFlow<WorkoutData?> =
        combine(c.plans.all, c.plans.exercises, c.log.history, today, pending) { plans, ex, history, t, p ->
            WorkoutData(plans, merge(history, p), t, ex)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The day shown: its id, or null for "the next day". */
    var selectedTab by mutableStateOf<String?>(null)

    /** The lift the logger is on; null: the logger is closed. */
    var openLift by mutableStateOf<String?>(null)
    var focus by mutableStateOf<FocusTarget?>(null)
    var correction by mutableStateOf<Correction?>(null)
    val drafts = mutableStateMapOf<String, Draft>()
    val errors = mutableStateMapOf<String, String>()

    /** A channel, not a shared flow: a message sent from another screen waits for this one to show it. */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    init {
        // Another plan in use: what was open or typed belongs to the old one.
        viewModelScope.launch {
            var last: Long? = null
            data.collect { d ->
                val id = d?.plan?.id ?: return@collect
                if (last != null && last != id) {
                    selectedTab = null
                    openLift = null
                    focus = null
                    correction = null
                    errors.clear()
                }
                last = id
            }
        }
    }

    /** Call when the app comes back to the front: the date may have changed. */
    fun refreshToday() {
        val t = todayProvider()
        if (t != today.value) {
            today.value = t
            drafts.clear()
            pending.value = emptyList()
        }
    }

    fun currentDayId(d: WorkoutData): String? {
        val plan = d.plan?.plan ?: return null
        val sel = selectedTab
        if (sel != null && plan.day(sel) != null) return sel
        return Order.nextDay(plan.days, d.planHistory, d.today).id
    }

    fun selectTab(id: String) {
        selectedTab = id
        openLift = null
        correction = null
    }

    private fun key(dayId: String, exerciseId: String) = "${today.value}|${data.value?.plan?.id}|$dayId|$exerciseId"

    /** What's wrong with what was typed for a lift, if anything. */
    fun error(dayId: String, exerciseId: String): String? = errors[key(dayId, exerciseId)]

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
        errors.remove(key(dayId, lift.id))
        drafts[key(dayId, lift.id)] = d.copy(weight = text.filter { it.isDigit() || it == '.' || it == ',' }.take(8))
    }

    fun editReps(dayId: String, lift: LiftModel, i: Int, text: String) {
        val d = draft(dayId, lift)
        errors.remove(key(dayId, lift.id))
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
        errors.remove(key(dayId, lift.id))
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
        errors.remove(key(dayId, lift.id))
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
        val t = now()
        val newSets = (logged..i).map { s -> LoggedSet(weight, vals[s], parseRir(d.rir.getOrElse(s) { "" })) }

        // What the history will be once saved, so the next step is right straight away.
        val todayDate = today.value
        val base = data.value?.history.orEmpty()
        val plan = data.value?.plan
        // Today's sets of a lift stay together, also when it was started on another day or plan (P76).
        val existing = lift.suggestion.today
        val toDay = existing?.dayId ?: dayId
        val toPlan = if (existing != null) existing.planId else plan?.id
        val updated = SessionLog(lift.id, todayDate, toDay, existing?.sets.orEmpty().take(logged) + newSets, t, toPlan)
        pending.value = pending.value.filterNot { it.same(updated) } + updated
        val after = base.filterNot { it.same(updated) } + updated

        viewModelScope.launch {
            newSets.forEachIndexed { j, s ->
                c.log.saveSet(lift.id, todayDate, toDay, logged + j, s.weightKg, s.reps, s.rir, t + j, plan?.versionId, toPlan)
            }
        }

        val next = Order.nextStep(day.day, day.program, todayDate, after)
        if (next == null) {
            c.timer.skip()
            openLift = null
            focus = null
            _messages.trySend("Last set logged. Workout done.")
            return
        }
        c.timer.start(lift.eff.restSec, upNextLabel(next), dayId)
        goTo(next)
    }

    fun upNextLabel(s: Step) = "${s.name} · set ${s.setIndex + 1}"

    /**
     * Open the lift and put the cursor on its set. The logger sends it to the weight instead
     * if that's still empty (prototype focusStep).
     */
    fun goTo(step: Step) {
        openLift = step.exerciseId
        focus = FocusTarget(step.exerciseId, step.setIndex)
    }

    /** Open the logger on the next set of [dayId] (the running rest's day), else of the day shown. False: nothing left to do. */
    fun openNextSet(dayId: String?): Boolean {
        val d = data.value ?: return false
        val id = dayId?.takeIf { d.plan?.plan?.day(it) != null } ?: currentDayId(d) ?: return false
        val next = DayModel.build(d, id)?.next ?: return false
        if (selectedTab != id) selectTab(id)
        goTo(next)
        return true
    }

    fun startCorrection(lift: LiftModel, i: Int) {
        val session = lift.suggestion.today ?: return
        val s = session.sets.getOrNull(i) ?: return
        correction =
            Correction(
                lift.id,
                lift.eff.exercise.name,
                session.dayId,
                session.planId,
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
            val version = data.value?.plan?.versionId
            c.log.saveSet(c0.exerciseId, todayDate, c0.dayId, c0.setIndex, w, r, parseRir(c0.rir), now(), version, c0.planId)
            _messages.trySend("Updated set ${c0.setIndex + 1}")
        }
        pending.value =
            pending.value.map { p ->
                val same = p.exerciseId == c0.exerciseId && p.date == todayDate && p.dayId == c0.dayId && p.planId == c0.planId
                if (same && c0.setIndex < p.sets.size) {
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
        dropPending(e)
        viewModelScope.launch {
            c.log.replaceEntry(e.exerciseId, e.date, e.dayId, sets, now(), e.planId)
            _messages.trySend("Updated the entry from ${io.github.m3rcury02.liftlog.engine.Dates.day(e.date, today.value)}")
        }
    }

    /** History delete (SPEC 8.4, DECISIONS P43): a user action, after a second tap. */
    fun deleteEntry(e: SessionLog) {
        dropPending(e)
        if (e.date == today.value) drafts.keys.filter { it.endsWith("|${e.exerciseId}") }.forEach(drafts::remove)
        viewModelScope.launch {
            c.log.deleteEntry(e.exerciseId, e.date, e.dayId, e.planId)
            _messages.trySend("Deleted the entry from ${io.github.m3rcury02.liftlog.engine.Dates.day(e.date, today.value)}")
        }
    }

    /** Block start and early deload (SPEC 6.4, 8.5). */
    fun saveProgramSettings(s: io.github.m3rcury02.liftlog.engine.ProgramSettings, message: String) {
        viewModelScope.launch {
            c.settings.save(s)
            _messages.trySend(message)
        }
    }

    /** Forget optimistic sets for an entry (after it's deleted from history). */
    private fun dropPending(e: SessionLog) {
        pending.value = pending.value.filterNot { it.same(e) }
    }

    /** Put another plan in use (DECISIONS P75). [startCycle]: its training cycle starts that Monday. */
    fun usePlan(p: SavedPlan, startCycle: LocalDate?) {
        viewModelScope.launch {
            c.plans.switchTo(p.id, startCycle)
            message(PlanSwitch.message(p, startCycle))
        }
    }

    fun message(text: String) {
        _messages.trySend(text)
    }

    companion object {
        private fun SessionLog.same(o: SessionLog) =
            exerciseId == o.exerciseId && date == o.date && dayId == o.dayId && planId == o.planId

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
