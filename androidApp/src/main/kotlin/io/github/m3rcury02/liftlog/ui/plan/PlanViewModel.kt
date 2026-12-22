package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.ExerciseEntity
import io.github.m3rcury02.liftlog.data.Mappers
import io.github.m3rcury02.liftlog.data.PlanVersionEntity
import io.github.m3rcury02.liftlog.data.SavedPlan
import io.github.m3rcury02.liftlog.engine.Dates
import io.github.m3rcury02.liftlog.engine.ProgramSettings
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.LifterProfile
import io.github.m3rcury02.liftlog.plan.PastedAnswer
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.plan.PlanEdits
import io.github.m3rcury02.liftlog.plan.PlanRemap
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanSummary
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.Problem
import io.github.m3rcury02.liftlog.plan.UserEdits
import io.github.m3rcury02.liftlog.ui.WorkoutViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Where the text being checked came from. */
enum class Origin {
    /** An AI's answer, or a plan file. */
    ANSWER,

    /** The plan in a backup. */
    BACKUP,

    /** An earlier version of the plan in use, so it can only replace that one. */
    OLD_VERSION,
}

/** What accepting a plan does with it, when there already is one (DECISIONS P72). */
enum class Target {
    /** A new version of the plan in use. */
    UPDATE,

    /** Its own plan, in use from now on. */
    ADD_AND_USE,

    /** Its own plan, for another time. */
    ADD,
}

/**
 * A plan that passed validation, under review before Accept (SPEC 4, 8 screen 6). [choices]
 * holds the answer for each possible duplicate: the old id to treat it as, or null to keep it
 * separate.
 */
data class Review(
    val original: LiftPlan,
    /** The plan in use, if there is one. */
    val inUse: LiftPlan?,
    val known: List<PlanDiff.Known>,
    val validatorWarnings: List<Problem>,
    val target: Target = Target.UPDATE,
    /** False when going back to an earlier version: that's always the plan in use. */
    val canAdd: Boolean = true,
    /** The names of all plans, so a new one gets its own. */
    val names: Set<String> = emptySet(),
    val choices: Map<String, String?> = emptyMap(),
    /** Fields the user changed by hand, per exercise. */
    val edited: Map<String, Set<String>> = emptyMap(),
    /** Hand-edited fields where the user chose the new plan's value ("exerciseId|field"). */
    val takeTheirs: Set<String> = emptySet(),
) {
    /** What the plan is compared with: the one it replaces. A plan of its own replaces nothing. */
    val current: LiftPlan? get() = inUse.takeIf { target == Target.UPDATE }

    /** The plan with every "same lift" choice applied. */
    val remapped: LiftPlan by lazy {
        choices.entries.fold(original) { p, (newId, oldId) ->
            if (oldId != null && PlanRemap.blockedReason(p, newId, oldId) == null) PlanRemap.apply(p, newId, oldId) else p
        }
    }

    /** Where the new plan disagrees with a value the user set by hand (SPEC 8 screen 7). */
    val conflicts: List<UserEdits.Conflict> by lazy {
        current?.let { UserEdits.conflicts(it, remapped, edited) }.orEmpty()
    }

    /** What will be accepted: remaps applied, and "keep mine" values put back. */
    val plan: LiftPlan by lazy {
        val keep = conflicts.filter { key(it) !in takeTheirs }
        val old = current
        when {
            old != null -> if (keep.isEmpty()) remapped else UserEdits.keepMine(old, remapped, keep)
            else -> remapped.copy(name = ownName(remapped.name, names))
        }
    }

    /** The hand-edit flags after accepting: fields where the new value was taken are cleared. */
    val editedAfter: Map<String, Set<String>> by lazy {
        edited.mapValues { (id, fields) -> fields.filterNot { "$id|$it" in takeTheirs }.toSet() }
    }

    /** Duplicates as found in the plan as pasted, so choices can be changed back. */
    val duplicates: List<PlanDiff.New> by lazy {
        PlanDiff.compare(current, original, known).new.filter { it.possibleDuplicates.isNotEmpty() }
    }

    val diff: PlanDiff by lazy { PlanDiff.compare(current, plan, known) }

    val summary: PlanSummary by lazy { PlanSummary.of(plan) }

    fun blockedReason(newId: String, oldId: String): String? = PlanRemap.blockedReason(original, newId, oldId)

    companion object {
        fun key(c: UserEdits.Conflict) = "${c.exerciseId}|${c.field}"

        /** "Gym", or "Gym (2)" when there already is one: two plans with one name can't be told apart. */
        fun ownName(name: String, taken: Set<String>): String {
            if (name !in taken) return name
            return (2..999).map { n -> " ($n)".let { name.take(80 - it.length) + it } }.first { it !in taken }
        }

        /**
         * Whether [new] reads as another version of [old]: at least half of the old plan's lifts are
         * still in it. Only the starting choice; the lifter decides.
         */
        fun looksLikeUpdate(old: LiftPlan, new: LiftPlan): Boolean {
            val ids = new.exercises.map { it.id }.toSet()
            return old.exercises.count { it.id in ids } * 2 >= old.exercises.size
        }
    }
}

class PlanViewModel(
    private val c: AppContainer,
    private val now: () -> Long = System::currentTimeMillis,
    val today: () -> LocalDate = WorkoutViewModel::systemToday,
) : ViewModel() {
    /** Every plan, oldest first, removed ones too. */
    val plans: StateFlow<List<SavedPlan>> = c.plans.all.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val current: StateFlow<SavedPlan?> = c.plans.current.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The date of each plan's last session. */
    val lastUsed: StateFlow<Map<Long, LocalDate>> =
        c.log.history
            .map { h ->
                buildMap { h.forEach { s -> s.planId?.let { id -> put(id, maxOf(s.date, this[id] ?: s.date)) } } }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val versions: StateFlow<List<PlanVersionEntity>> = c.plans.versions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val exercises: StateFlow<List<ExerciseEntity>> = c.plans.exercises.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var pasted by mutableStateOf("")
    var problems by mutableStateOf<List<Problem>>(emptyList())

    /** Why the last paste can't be used (DECISIONS P82), or null. [problems] go with a plan that has mistakes. */
    var trouble by mutableStateOf<PastedAnswer.Kind?>(null)
        private set
    private var origin = Origin.ANSWER
    var review by mutableStateOf<Review?>(null)
    var busy by mutableStateOf(false)

    /**
     * Start an import, optionally with text already in the box (an answer, an old version, a
     * backup's plan).
     */
    fun startImport(text: String = "", from: Origin = Origin.ANSWER) {
        pasted = text
        problems = emptyList()
        trouble = null
        review = null
        origin = from
        if (text.isNotBlank()) check()
    }

    /** Extract, validate, then summary and diff (SPEC 3.1–3.3, 4). Nothing is saved here. */
    fun check() {
        val answer = PastedAnswer.check(pasted)
        val r = answer.check
        trouble = answer.kind
        if (!answer.ok) {
            problems = r.errors
            review = null
            return
        }
        problems = emptyList()
        val new = r.plan!!
        val inUse = current.value?.plan
        review =
            Review(
                original = new,
                inUse = inUse,
                known = exercises.value.map { PlanDiff.Known(it.id, it.name, it.archived, Mappers.load(it.load)) },
                validatorWarnings = r.warnings,
                target = if (inUse == null) Target.UPDATE else startingTarget(inUse, new),
                canAdd = inUse != null && origin != Origin.OLD_VERSION,
                names = plans.value.map { it.plan.name }.toSet(),
                edited = editedFlags(),
            )
    }

    /** The choice the review starts with: what was asked for in the plan helper, else what the plan looks like. */
    private fun startingTarget(inUse: LiftPlan, new: LiftPlan): Target =
        when {
            origin == Origin.OLD_VERSION -> Target.UPDATE
            origin == Origin.ANSWER && c.prefs.aiMode == PlanRequest.Mode.CHANGE.name -> Target.UPDATE
            origin == Origin.ANSWER && c.prefs.aiMode == PlanRequest.Mode.DESIGN.name -> Target.ADD_AND_USE
            Review.looksLikeUpdate(inUse, new) -> Target.UPDATE
            else -> Target.ADD_AND_USE
        }

    fun setTarget(t: Target) {
        review = review?.copy(target = t)
    }

    /** Fields the user changed by hand in the plan in use, per exercise. */
    fun editedFlags(): Map<String, Set<String>> = current.value?.handEdits.orEmpty()

    fun choose(newId: String, oldId: String?) {
        val r = review ?: return
        review = r.copy(choices = r.choices + (newId to oldId))
    }

    /** "Keep mine" (false) or "Take the new plan's" (true) for a hand-edited field. */
    fun takeTheirs(c: UserEdits.Conflict, theirs: Boolean) {
        val r = review ?: return
        val k = Review.key(c)
        review = r.copy(takeTheirs = if (theirs) r.takeTheirs + k else r.takeTheirs - k)
    }

    fun backToPaste() {
        review = null
    }

    /** Accept, as [Review.target] says. Logs are never touched; a safety copy is written first. */
    fun accept(onDone: (String) -> Unit) {
        val r = review ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val message =
                    when {
                        r.inUse == null || r.target == Target.UPDATE -> {
                            // Counted before: the list may or may not have caught up right after.
                            val n = versions.value.size + 1
                            c.plans.acceptImport(r.plan, now(), r.editedAfter)
                            "Plan accepted: version $n. Your history is unchanged."
                        }
                        r.target == Target.ADD_AND_USE -> {
                            // A cycle starts at week 1 with the plan.
                            val start = r.plan.blockSchedule?.let { Dates.mondayOf(today()) }
                            c.plans.addPlan(r.plan, "import", now(), use = true, settings = ProgramSettings(start))
                            "Now using “${r.plan.name}”. “${r.inUse.name}” is still in My plan."
                        }
                        else -> {
                            c.plans.addPlan(r.plan, "import", now(), use = false)
                            "Saved “${r.plan.name}” in My plan. You’re still on “${r.inUse.name}”."
                        }
                    }
                review = null
                pasted = ""
                c.prefs.aiMode = null
                c.prefs.aiSentAt = 0
                onDone(message)
            } finally {
                busy = false
            }
        }
    }

    fun usePlan(p: SavedPlan, startCycle: LocalDate?, onDone: (String) -> Unit) {
        viewModelScope.launch {
            c.plans.switchTo(p.id, startCycle)
            onDone(PlanSwitch.message(p, startCycle))
        }
    }

    /** Take a plan off the list, or put it back (DECISIONS P72). Its versions and history stay. */
    fun setRemoved(p: SavedPlan, removed: Boolean) {
        viewModelScope.launch { c.plans.setRemoved(p.id, removed) }
    }

    /** Give a plan another name. Returns what's wrong with [name], or null when it's saved. */
    fun rename(p: SavedPlan, name: String): String? {
        val n = name.trim()
        if (n == p.plan.name) return null
        if (plans.value.any { it.id != p.id && !it.removed && it.plan.name == n }) return "You already have a plan with this name."
        return when (val r = PlanEdits.rename(p.plan, n)) {
            is PlanEdits.Refused -> r.problems.joinToString("\n")
            is PlanEdits.Ok -> {
                viewModelScope.launch { c.plans.rename(p.id, r.plan, now()) }
                null
            }
        }
    }

    fun exportJson(p: SavedPlan? = current.value): String? = p?.plan?.let(PlanValidator::encode)

    private fun template(): String = c.appContext.assets.open(PROMPT_ASSET).bufferedReader().use { it.readText() }

    /** Lifts outside the plan in use that the AI should know the ids of: past ones, and those on other plans. */
    private fun knownLifts(): List<ExerciseDef> {
        val inPlan = current.value?.plan?.exercises.orEmpty().map { it.id }.toSet()
        return exercises.value.filter { it.id !in inPlan }.map(Mappers::def)
    }

    fun conversionPrompt(): String = ConversionPrompt.fill(template(), current.value?.plan, knownLifts())

    /** The plan helper's message for the AI (DECISIONS P67, P82): only a change carries the whole current plan. */
    fun helperPrompt(r: PlanRequest): String = ConversionPrompt.build(template(), current.value?.plan, r, knownLifts())

    /** The lifter's answers from last time (DECISIONS P70), or none. */
    fun savedProfile(): LifterProfile = LifterProfile.decode(c.prefs.lifterProfile)

    fun saveProfile(p: LifterProfile) {
        c.prefs.lifterProfile = if (p.isEmpty) null else LifterProfile.encode(p)
    }

    /** What to paste into the same AI chat when its answer didn't pass the checks. */
    fun fixMessage(): String = ConversionPrompt.fixMessage(problems)

    /** The same for a new chat, which hasn't seen the instructions or the plan. */
    fun fixRequest(): String = ConversionPrompt.fixRequest(template(), pasted, problems)

    /** The AI app used last, by package name. */
    val lastAiApp: String? get() = c.prefs.aiApp

    /**
     * A message for the AI was sent or copied: from now on, a copied answer is picked up when the
     * app comes back to the front (DECISIONS P77). [mode] is null when it's about the same plan as before.
     */
    fun sentToAi(app: String?, mode: PlanRequest.Mode?) {
        if (app != null) c.prefs.aiApp = app
        if (mode != null) c.prefs.aiMode = mode.name
        c.prefs.aiSentAt = now()
    }

    /** The answer was pasted by hand: stop looking for it. */
    fun answerPasted() {
        c.prefs.aiSentAt = 0
    }

    suspend fun versionJson(id: Long): String? = c.plans.version(id)?.let(PlanValidator::encode)

    companion object {
        const val PROMPT_ASSET = "plan-import-prompt.md"

        fun factory(c: AppContainer) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = PlanViewModel(c) as T
            }
    }
}
