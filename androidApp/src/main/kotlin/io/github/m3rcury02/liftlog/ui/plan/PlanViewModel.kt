package io.github.m3rcury02.liftlog.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.m3rcury02.liftlog.AppContainer
import io.github.m3rcury02.liftlog.data.CurrentPlan
import io.github.m3rcury02.liftlog.data.ExerciseEntity
import io.github.m3rcury02.liftlog.data.Mappers
import io.github.m3rcury02.liftlog.data.PlanVersionEntity
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.JsonExtractor
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.LifterProfile
import io.github.m3rcury02.liftlog.plan.PastedAnswer
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.plan.PlanRemap
import io.github.m3rcury02.liftlog.plan.PlanRequest
import io.github.m3rcury02.liftlog.plan.PlanSummary
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.Problem
import io.github.m3rcury02.liftlog.plan.UserEdits
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * A plan that passed validation, under review before Accept (SPEC 4, 8 screen 6). [choices]
 * holds the answer for each possible duplicate: the old id to treat it as, or null to keep it
 * separate.
 */
data class Review(
    val original: LiftPlan,
    val current: LiftPlan?,
    val known: List<PlanDiff.Known>,
    val validatorWarnings: List<Problem>,
    val choices: Map<String, String?> = emptyMap(),
    /** Fields the user changed by hand, per exercise. */
    val edited: Map<String, Set<String>> = emptyMap(),
    /** Hand-edited fields where the user chose the new plan's value ("exerciseId|field"). */
    val takeTheirs: Set<String> = emptySet(),
) {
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
        if (current == null || keep.isEmpty()) remapped else UserEdits.keepMine(current, remapped, keep)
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
    }
}

class PlanViewModel(private val c: AppContainer, private val now: () -> Long = System::currentTimeMillis) : ViewModel() {
    val current: StateFlow<CurrentPlan?> = c.plans.current.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val versions: StateFlow<List<PlanVersionEntity>> = c.plans.versions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val exercises: StateFlow<List<ExerciseEntity>> = c.plans.exercises.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var pasted by mutableStateOf("")

    /** Why the last check couldn't use the paste (DECISIONS P72); [PastedAnswer.Kind.MISTAKES] has [problems]. */
    var trouble by mutableStateOf<PastedAnswer.Kind?>(null)
    var problems by mutableStateOf<List<Problem>>(emptyList())
    var review by mutableStateOf<Review?>(null)
    var busy by mutableStateOf(false)

    /** Start an import, optionally with text already in the box (an old version, a backup's plan). */
    fun startImport(text: String = "") {
        pasted = text
        trouble = null
        problems = emptyList()
        review = null
        if (text.isNotBlank()) check()
    }

    /**
     * Extract, validate, then summary and diff (SPEC 3.1–3.3, 4). Nothing is saved here. What
     * isn't an AI's answer with a plan (Restbell's own message, a link, a cut-off answer) is
     * named before the validator runs (DECISIONS P72).
     */
    fun check() {
        val r = PastedAnswer.check(pasted)
        trouble = r.kind
        problems = if (r.kind == PastedAnswer.Kind.MISTAKES) r.check.errors else emptyList()
        if (!r.ok) {
            review = null
            return
        }
        review =
            Review(
                original = r.check.plan!!,
                current = current.value?.plan,
                known = exercises.value.map { PlanDiff.Known(it.id, it.name, it.archived) },
                validatorWarnings = r.check.warnings,
                edited = editedFlags(),
            )
    }

    /** Fields the user changed by hand, per exercise, as the database last reported them. */
    fun editedFlags(): Map<String, Set<String>> =
        exercises.value.associate { it.id to Mappers.decodeList(it.userEditedFields).toSet() }.filterValues { it.isNotEmpty() }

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

    /** Accept: a new plan version. Logs are never touched; a safety copy is written first. */
    fun accept(onDone: (String) -> Unit) {
        val r = review ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                c.plans.acceptImport(r.plan, now(), r.editedAfter)
                askedAt = null
                val n = versions.value.size + 1
                review = null
                pasted = ""
                onDone("Plan accepted: version $n. Your history is unchanged.")
            } finally {
                busy = false
            }
        }
    }

    fun exportJson(): String? = current.value?.plan?.let(PlanValidator::encode)

    private fun template(): String = c.appContext.assets.open(PROMPT_ASSET).bufferedReader().use { it.readText() }

    fun conversionPrompt(): String = ConversionPrompt.fill(template(), exportJson())

    /** The plan helper's message for the AI (DECISIONS P67), with the current plan in it. */
    fun helperPrompt(r: PlanRequest): String = ConversionPrompt.build(template(), exportJson(), r)

    /** The lifter's answers from last time (DECISIONS P70), or none. */
    fun savedProfile(): LifterProfile = LifterProfile.decode(c.prefs.lifterProfile)

    fun saveProfile(p: LifterProfile) {
        c.prefs.lifterProfile = if (p.isEmpty) null else LifterProfile.encode(p)
    }

    /** What to send back to the AI when its answer didn't pass the checks: it works in a new chat too. */
    fun fixMessage(): String {
        val answer = (JsonExtractor.extract(pasted) as? JsonExtractor.Found)?.json ?: pasted
        return ConversionPrompt.fixMessage(problems, template(), answer)
    }

    /**
     * When Restbell last sent the AI a message and is waiting for its answer on the clipboard
     * (DECISIONS P72). Kept in preferences: Android may close Restbell while the AI app is open.
     */
    var askedAt: Long?
        get() = askedState
        set(v) {
            askedState = v
            c.prefs.aiAskedAt = v
        }
    private var askedState by mutableStateOf(c.prefs.aiAskedAt)

    /** A message went to the AI app [app] (a package name), or by the share sheet or Copy (null). */
    fun asked(app: String? = null) {
        askedAt = now()
        if (app != null) c.prefs.aiApp = app
    }

    /** The AI app used last time, to send a follow-up to the same chat. */
    val lastAiApp: String? get() = c.prefs.aiApp

    /**
     * A clip copied at [copiedAt] (the clipboard's own time): the AI's answer to check without a
     * tap, or null. Only clips copied after Restbell asked count, each is looked at once, and only
     * one that may hold a plan (or is a chat link to explain) is taken, so ordinary copying is left
     * alone. [read] reads the clip, which Android 12+ announces, so it runs only for a new clip.
     */
    fun newAnswer(copiedAt: Long, read: () -> String?): String? {
        val since = askedAt ?: return null
        if (now() - since > WAIT_MS) {
            askedAt = null // asked long ago: whatever is copied now is for something else
            return null
        }
        if (copiedAt <= since) return null
        askedAt = copiedAt
        return read()?.takeIf { PastedAnswer.looksLikeAnswer(it) }
    }

    suspend fun versionJson(id: Long): String? = c.plans.version(id)?.let(PlanValidator::encode)

    companion object {
        const val PROMPT_ASSET = "plan-import-prompt.md"

        /** How long Restbell watches the clipboard for the AI's answer after asking: AI answers take minutes. */
        const val WAIT_MS = 2 * 60 * 60 * 1000L

        fun factory(c: AppContainer) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = PlanViewModel(c) as T
            }
    }
}
