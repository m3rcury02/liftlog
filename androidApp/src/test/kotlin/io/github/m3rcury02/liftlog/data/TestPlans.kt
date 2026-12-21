package io.github.m3rcury02.liftlog.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import io.github.m3rcury02.liftlog.plan.ExerciseDef
import io.github.m3rcury02.liftlog.plan.LiftPlan
import io.github.m3rcury02.liftlog.plan.Load
import io.github.m3rcury02.liftlog.plan.PlanBlock
import io.github.m3rcury02.liftlog.plan.PlanDay
import io.github.m3rcury02.liftlog.plan.PlanLift
import org.robolectric.Shadows.shadowOf
import java.io.File

/** The lifter's real backup, and a small second plan that shares two of its lifts. */
object TestPlans {
    val realBackup = File(System.getProperty("liftlog.repoRoot"), "examples/history-backup.json").readText()

    val travel =
        LiftPlan(
            name = "Travel",
            exercises =
                listOf(
                    ExerciseDef("hack-squat", "Squat machine", Load.TOTAL, 2.5),
                    ExerciseDef("bench-press", "Bench press", Load.TOTAL, 2.5),
                    ExerciseDef("push-up", "Push-up", Load.BODYWEIGHT_PLUS, 2.5),
                ),
            days =
                listOf(
                    PlanDay(
                        "A",
                        "Hotel",
                        listOf(
                            PlanBlock(listOf(PlanLift("hack-squat", 2, listOf(12, 20), "1-2", 60))),
                            PlanBlock(listOf(PlanLift("push-up", 3, listOf(8, 20), "1-2", 60))),
                        ),
                    ),
                    PlanDay("B", "Gym", listOf(PlanBlock(listOf(PlanLift("bench-press", 3, listOf(8, 12), "1-2", 90))))),
                ),
        )

    /** Pretends an app is on the phone, with or without taking shared text. */
    fun install(pkg: String, takesText: Boolean) {
        val pm = shadowOf(ApplicationProvider.getApplicationContext<Context>().packageManager)
        val main = ComponentName(pkg, "$pkg.Main")
        pm.addActivityIfNotPresent(main)
        pm.addIntentFilterForActivity(main, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) })
        if (takesText) {
            val filter = IntentFilter(Intent.ACTION_SEND).apply { addCategory(Intent.CATEGORY_DEFAULT) }
            filter.addDataType("text/plain")
            pm.addIntentFilterForActivity(main, filter)
        }
    }
}
