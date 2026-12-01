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
import io.github.m3rcury02.liftlog.data.PlanVersionEntity
import io.github.m3rcury02.liftlog.plan.ConversionPrompt
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.PlanDiff
import io.github.m3rcury02.liftlog.plan.PlanRemap
import io.github.m3rcury02.liftlog.plan.PlanSummary
import io.github.m3rcury02.liftlog.plan.PlanValidator
import io.github.m3rcury02.liftlog.plan.Problem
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
) {
    /** The plan with every "same lift" choice applied. */
    val plan: LiftPlan by lazy {
        choices.entries.fold(original) { p, (newId, oldId) ->
            if (oldId != null && PlanRemap.blockedReason(p, newId, oldId) == null) PlanRemap.apply(p, newId, oldId) else p
        }
    }

    /** Duplicates as found in the plan as pasted, so choices can be changed back. */
    val duplicates: List<PlanDiff.New> by lazy {
        PlanDiff.compare(current, original, known).new.filter { it.possibleDuplicates.isNotEmpty() }
    }

    val diff: PlanDiff by lazy { PlanDiff.compare(current, plan, known) }

    val summary: PlanSummary by lazy { PlanSummary.of(plan) }

    fun blockedReason(newId: String, oldId: String): String? = PlanRemap.blockedReason(original, newId, oldId)
}

class PlanViewModel(private val c: AppContainer, private val now: () -> Long = System::currentTimeMillis) : ViewModel() {
    val current: StateFlow<CurrentPlan?> = c.plans.current.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val versions: StateFlow<List<PlanVersionEntity>> = c.plans.versions.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val exercises: StateFlow<List<ExerciseEntity>> = c.plans.exercises.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var pasted by mutableStateOf("")
    var problems by mutableStateOf<List<Problem>>(emptyList())
    var review by mutableStateOf<Review?>(null)
    var busy by mutableStateOf(false)

    /** Start an import, optionally with text already in the box (an old version, a backup's plan). */
    fun startImport(text: String = "") {
        pasted = text
        problems = emptyList()
        review = null
        if (text.isNotBlank()) check()
    }

    /** Extract, validate, then summary and diff (SPEC 3.1–3.3, 4). Nothing is saved here. */
    fun check() {
        val r = PlanValidator.validatePasted(pasted)
        if (!r.ok) {
            problems = r.errors
            review = null
            return
        }
        problems = emptyList()
        review =
            Review(
                original = r.plan!!,
                current = current.value?.plan,
                known = exercises.value.map { PlanDiff.Known(it.id, it.name, it.archived) },
                validatorWarnings = r.warnings,
            )
    }

    fun choose(newId: String, oldId: String?) {
        val r = review ?: return
        review = r.copy(choices = r.choices + (newId to oldId))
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
                c.plans.accept(r.plan, "import", now())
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

    fun conversionPrompt(): String {
        val template = c.appContext.assets.open(PROMPT_ASSET).bufferedReader().use { it.readText() }
        return ConversionPrompt.fill(template, exportJson())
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
