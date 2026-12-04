package io.github.m3rcury02.liftlog.ui.editor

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
import io.github.m3rcury02.liftlog.engine.Format
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanEdits
import io.github.m3rcury02.liftlog.plan.PlanLift
import io.github.m3rcury02.liftlog.plan.Rir
import io.github.m3rcury02.liftlog.plan.Technique
import io.github.m3rcury02.liftlog.plan.Warmup
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The Edit lift form as typed (strings, so half-typed numbers are fine). */
data class LiftFormText(
    val name: String,
    val sets: String,
    val repMin: String,
    val repMax: String,
    val rir: String,
    val rest: String,
    val step: String,
    val bar: String,
    val load: Load,
    val warmup: Warmup,
    val technique: Technique,
    val cue: String,
) {
    companion object {
        fun of(ex: ExerciseDef, l: PlanLift) =
            LiftFormText(
                name = ex.name,
                sets = "${l.sets}",
                repMin = "${l.repMin}",
                repMax = "${l.repMax}",
                rir = l.rirRange.display,
                rest = "${l.restAfterSec}",
                step = Format.num(ex.incrementKg),
                bar = Format.num(ex.barKg ?: 0.0),
                load = ex.load,
                warmup = l.warmup,
                technique = l.technique,
                cue = l.cue.orEmpty(),
            )
    }
}

/** The plan editor (SPEC 8 screen 7). Every save is a new plan version, tagged "edit". */
class EditorViewModel(private val c: AppContainer, private val now: () -> Long = System::currentTimeMillis) : ViewModel() {
    val current: StateFlow<CurrentPlan?> = c.plans.current.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val exercises: StateFlow<List<ExerciseEntity>> = c.plans.exercises.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var form by mutableStateOf<LiftFormText?>(null)
    var error by mutableStateOf<String?>(null)
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    fun startEdit(dayId: String, exerciseId: String) {
        val p = current.value?.plan ?: return
        val ex = p.exercise(exerciseId) ?: return
        val l = p.day(dayId)?.lifts?.firstOrNull { it.exercise == exerciseId } ?: return
        form = LiftFormText.of(ex, l)
        error = null
    }

    /** Validate the form (the prototype's saveEdit messages), then save as a new version. */
    fun saveForm(dayId: String, exerciseId: String, onDone: () -> Unit) {
        val f = form ?: return
        val sets = f.sets.trim().toIntOrNull()
        val rest = f.rest.trim().toIntOrNull()
        val lo = f.repMin.trim().toIntOrNull()
        val hi = f.repMax.trim().toIntOrNull()
        val step = Format.parseWeight(f.step)
        val bar = Format.parseWeight(f.bar.ifBlank { "0" })
        // Our own form: an en dash is fine here, unlike in an imported plan.
        val rir = f.rir.trim().replace('–', '-').replace('—', '-')
        error =
            when {
                f.name.isBlank() -> "Give the lift a name."
                f.name.trim().length > 60 -> "Keep the name to 60 characters."
                sets == null || sets !in 1..10 -> "Sets must be a whole number from 1 to 10."
                rest == null || rest !in 10..900 -> "Rest timer must be between 10 and 900 seconds."
                lo == null || hi == null || lo < 1 || hi > 100 || lo > hi -> "Enter a rep range like 8 to 12."
                Rir.parse(rir) == null -> "Reps spare must be a number like 2, or a range like 1-2."
                step == null || step < 0.25 || step > 50 -> "Weight jump must be between 0.25 and 50 kg."
                bar == null || bar > 50 -> "Bar weight must be between 0 and 50 kg."
                f.cue.trim().length > 80 -> "Keep the cue to 80 characters."
                else -> null
            }
        if (error != null) return
        val p = current.value?.plan ?: return
        val result =
            PlanEdits.editLift(
                p,
                dayId,
                exerciseId,
                PlanEdits.LiftForm(f.name, f.load, step!!, bar, sets!!, lo!!, hi!!, rir, rest!!, f.warmup, f.technique, f.cue),
            )
        apply(result, "Updated ${f.name.trim()}") {
            form = null
            onDone()
        }
    }

    fun moveLift(dayId: String, exerciseId: String, dir: Int) {
        val p = plan() ?: return
        edit(PlanEdits.moveLift(p, dayId, exerciseId, dir), "Moved")
    }

    fun moveBlock(dayId: String, blockIndex: Int, dir: Int) {
        val p = plan() ?: return
        edit(PlanEdits.moveBlock(p, dayId, blockIndex, dir), "Moved")
    }

    fun split(dayId: String, exerciseId: String) {
        val p = plan() ?: return
        edit(PlanEdits.splitLift(p, dayId, exerciseId), "Now in its own block")
    }

    fun joinAbove(dayId: String, blockIndex: Int) {
        val p = plan() ?: return
        edit(PlanEdits.joinBlockAbove(p, dayId, blockIndex), "Joined with the block above")
    }

    fun remove(dayId: String, exerciseId: String, onDone: () -> Unit = {}) {
        val p = plan() ?: return
        val name = p.exercise(exerciseId)?.name ?: exerciseId
        apply(PlanEdits.removeLift(p, dayId, exerciseId), "Removed $name. Its history stays.", onDone)
    }

    /** Add a lift: an existing exercise ([existingId]) or a new one ([newName], [newLoad], [newStep]). */
    fun add(
        dayId: String,
        existingId: String?,
        newName: String,
        newLoad: Load,
        newStep: String,
        sets: String,
        repMin: String,
        repMax: String,
        rir: String,
        rest: String,
        onDone: () -> Unit,
    ) {
        val p = plan() ?: return
        val s = sets.toIntOrNull()
        val lo = repMin.toIntOrNull()
        val hi = repMax.toIntOrNull()
        val r = rest.toIntOrNull()
        val q = rir.trim().replace('–', '-')
        val step = Format.parseWeight(newStep)
        error =
            when {
                existingId == null && newName.isBlank() -> "Give the lift a name, or pick one you've done before."
                s == null || s !in 1..10 -> "Sets must be a whole number from 1 to 10."
                lo == null || hi == null || lo < 1 || hi > 100 || lo > hi -> "Enter a rep range like 8 to 12."
                Rir.parse(q) == null -> "Reps spare must be a number like 2, or a range like 1-2."
                r == null || r !in 10..900 -> "Rest timer must be between 10 and 900 seconds."
                existingId == null && (step == null || step < 0.25 || step > 50) -> "Weight jump must be between 0.25 and 50 kg."
                else -> null
            }
        if (error != null) return
        val ex =
            existingId?.let { id ->
                p.exercise(id) ?: exercises.value.firstOrNull { it.id == id }?.let { Mappers.def(it) }
            } ?: ExerciseDef(newId(newName), newName.trim(), newLoad, step!!)
        apply(PlanEdits.addLift(p, dayId, ex, PlanLift(ex.id, s!!, listOf(lo!!, hi!!), q, r!!)), "Added ${ex.name}", onDone)
    }

    /** A new exercise id from its name, unique among every exercise ever seen (ids are permanent). */
    fun newId(name: String): String {
        val base = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(36).trim('-').ifEmpty { "lift" }
        val taken = exercises.value.map { it.id }.toSet() + plan()?.exercises.orEmpty().map { it.id }
        if (base !in taken) return base
        return (2..999).map { "$base-$it" }.first { it !in taken }
    }

    private fun plan() = current.value?.plan

    private fun edit(r: PlanEdits.Result, msg: String) = apply(r, msg) {}

    private fun apply(r: PlanEdits.Result, msg: String, onDone: () -> Unit) {
        when (r) {
            is PlanEdits.Refused -> error = r.problems.joinToString("\n")
            is PlanEdits.Ok -> {
                error = null
                viewModelScope.launch {
                    c.plans.saveEdit(r.plan, r.editedFields, now())
                    _messages.tryEmit(msg)
                    onDone()
                }
            }
        }
    }

    companion object {
        fun factory(c: AppContainer) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = EditorViewModel(c) as T
            }
    }
}
