package io.github.m3rcury02.liftlog.sync

/** What the phone and the shared copy both become. */
data class SyncResult(
    val doc: SyncDoc,
    /** Plans on the phone that turned out to be one of the shared copy's plans: the phone's id → that plan's id. */
    val sameAs: Map<Long, Long> = emptyMap(),
    /** The phone's entries (by the plan's new id) that the shared copy has in another place: take them out here. */
    val doubles: Set<EntryKey> = emptySet(),
)

/**
 * Bringing a phone and its shared copies together (DECISIONS P87). Pure: the app reads and
 * writes. For every part the latest change wins. Merging in any order, twice, or with an old
 * copy gives the same answer, so a lost or late upload costs nothing.
 */
object SyncMerge {
    /**
     * @param phone what's on the phone now. Each part's `changed` is the best the database knows:
     *   when a set was logged or a plan was saved.
     * @param last the result of this phone's last sync, to see what was changed here since. Null
     *   when it hasn't synced with this account yet.
     * @param copies the copies in Google Drive: normally one, none the first time, two when two
     *   phones uploaded at the same moment.
     */
    fun merge(phone: SyncDoc, last: SyncDoc?, copies: List<SyncDoc>, now: Long): SyncResult {
        val shared = copies.reduceOrNull(::join)
        // Plans are never deleted, so a phone without any was wiped. That must not read as deleting everything.
        val known = last?.takeUnless { phone.plans.isEmpty() && it.plans.isNotEmpty() }
        val mine = if (known == null && shared != null) align(phone, shared) else SyncResult(phone)
        val stamped = stamp(mine.doc, known, shared, now)
        return mine.copy(doc = tidy(if (shared == null) stamped else join(stamped, shared)))
    }

    /** Both copies' parts; where both have one, the one changed last. */
    fun join(a: SyncDoc, b: SyncDoc): SyncDoc {
        val entries = pick(states(a), states(b), { it.changed }, { it.rank })
        return SyncDoc(
            active = listOfNotNull(a.active, b.active).maxWithOrNull(compareBy({ it.changed }, { it.plan })),
            plans = pick(a.plans.associateBy { it.id }, b.plans.associateBy { it.id }, { it.changed }, { it.toString() }).values.toList(),
            exercises =
                pick(
                    a.exercises.associateBy { it.exercise.id },
                    b.exercises.associateBy { it.exercise.id },
                    { it.changed },
                    { it.toString() },
                ).values.toList(),
            log = entries.values.mapNotNull { it.live },
            deleted = entries.values.mapNotNull { it.gone },
        )
    }

    /** A log entry's place, whether it's there or was deleted. */
    private class EntryState(val live: SyncEntry?, val gone: SyncDeleted?) {
        val changed get() = live?.changed ?: gone!!.changed

        /** At the very same time: keeping beats deleting. */
        val rank get() = live?.let { "1$it" } ?: "0"
    }

    private fun states(d: SyncDoc): Map<EntryKey, EntryState> =
        d.deleted.associate { it.key to EntryState(null, it) } + d.log.associate { it.key to EntryState(it, null) }

    private fun <K, T> pick(a: Map<K, T>, b: Map<K, T>, changed: (T) -> Long, rank: (T) -> String): Map<K, T> =
        (a.keys + b.keys).associateWith { k ->
            val x = a[k]
            val y = b[k]
            when {
                x == null -> y!!
                y == null -> x
                changed(x) != changed(y) -> if (changed(x) > changed(y)) x else y
                else -> if (rank(x) >= rank(y)) x else y
            }
        }

    /** The phone's parts with the time of their last change, found by comparing with the last sync. */
    private fun stamp(phone: SyncDoc, last: SyncDoc?, shared: SyncDoc?, now: Long): SyncDoc {
        // Later than what it replaces, even if a phone's clock is wrong.
        fun after(changed: Long) = maxOf(now, changed + 1)

        fun <T> time(mine: T, own: Long, before: T?, there: T?, same: (T, T) -> Boolean, changed: (T) -> Long): Long =
            when {
                // Nothing to decide: both have it. (Also after a sync that was cut off halfway.)
                there != null && same(mine, there) -> changed(there)
                before != null -> if (same(mine, before)) changed(before) else after(changed(before))
                // New to this phone's sync, and different there although last logged at the same moment:
                // it was corrected here, so keep that.
                there != null && changed(there) == own -> own + 1
                else -> own
            }

        val lastPlans = last?.plans.orEmpty().associateBy { it.id }
        val sharedPlans = shared?.plans.orEmpty().associateBy { it.id }
        val plans =
            phone.plans.map { p ->
                val t = time(p, p.changed, lastPlans[p.id], sharedPlans[p.id], { a, b -> a == b.copy(changed = a.changed) }, { it.changed })
                p.copy(changed = t)
            }

        val lastExercises = last?.exercises.orEmpty().associateBy { it.exercise.id }
        val sharedExercises = shared?.exercises.orEmpty().associateBy { it.exercise.id }
        val exercises =
            phone.exercises.map { e ->
                val id = e.exercise.id
                val t = time(e, e.changed, lastExercises[id], sharedExercises[id], { a, b -> a.exercise == b.exercise }, { it.changed })
                e.copy(changed = t)
            }

        val lastLog = last?.log.orEmpty().associateBy { it.key }
        val sharedLog = shared?.log.orEmpty().associateBy { it.key }
        val lastDeleted = last?.deleted.orEmpty().associateBy { it.key }
        val sharedDeleted = shared?.deleted.orEmpty().associateBy { it.key }
        val log =
            phone.log.map { e ->
                val back = lastDeleted[e.key]
                val t =
                    if (back != null) {
                        after(back.changed)
                    } else {
                        time(e, e.changed, lastLog[e.key], sharedLog[e.key], { a, b -> a.entry == b.entry }, { it.changed })
                    }
                e.copy(changed = t)
            }
        val here = log.map { it.key }.toSet()
        val deleted =
            lastDeleted.values.filter { it.key !in here } +
                lastLog.values.filter { it.key !in here }.map { sharedDeleted[it.key] ?: SyncDeleted(it.key, after(it.changed)) }

        val active =
            phone.active?.plan?.let { id ->
                val before = last?.active
                val changed =
                    when {
                        shared?.active?.plan == id -> shared.active.changed
                        before == null -> if (shared?.active == null) now else 0 // first sync: the shared copy's plan stays in use
                        before.plan == id -> before.changed
                        else -> after(before.changed)
                    }
                SyncActive(id, changed)
            }
        return SyncDoc(active = active, plans = plans, exercises = exercises, log = log, deleted = deleted)
    }

    /**
     * The first time a phone meets the shared copy, the same training can be on both under other
     * ids: after moving phones with a one-plan backup, which doesn't name its plan. The same plan,
     * or the only one with that name, is one plan; a workout with the very same sets, logged at
     * the same moment, is one workout.
     */
    private fun align(phone: SyncDoc, shared: SyncDoc): SyncResult {
        val here = phone.plans.map { it.id }.toSet()
        val there = shared.plans.map { it.id }.toSet()
        val mine = phone.plans.filter { it.id !in there }.toMutableList()
        val theirs = shared.plans.filter { it.id !in here }.toMutableList()
        val sameAs = mutableMapOf<Long, Long>()

        fun match(a: SyncPlan, b: SyncPlan) {
            sameAs[a.id] = b.id
            mine -= a
            theirs -= b
        }
        for (p in mine.toList()) theirs.firstOrNull { it.plan == p.plan }?.let { match(p, it) }
        for (p in mine.toList()) {
            val named = theirs.filter { it.plan.name == p.plan.name }
            if (named.size == 1 && mine.count { it.plan.name == p.plan.name } == 1) match(p, named[0])
        }

        fun id(plan: Long?) = plan?.let { sameAs[it] ?: it }
        val sharedKeys = shared.log.map { it.key }.toSet()
        val sharedByMoment = shared.log.associateBy { listOf(it.entry.exercise, it.entry.date, it.entry.t, it.entry.sets) }
        val moved = phone.log.map { it.copy(entry = it.entry.copy(plan = id(it.entry.plan))) }
        val taken = moved.map { it.key }.toMutableSet()
        val doubles = mutableSetOf<EntryKey>()
        val log =
            moved.map { e ->
                val twin = sharedByMoment[listOf(e.entry.exercise, e.entry.date, e.entry.t, e.entry.sets)]
                if (e.key in sharedKeys || twin == null || !taken.add(twin.key)) return@map e
                doubles += e.key
                twin
            }
        val aligned =
            phone.copy(
                active = phone.active?.let { it.copy(plan = id(it.plan)!!) },
                plans = phone.plans.map { it.copy(id = id(it.id)!!) },
                log = log,
            )
        return SyncResult(aligned, sameAs, doubles)
    }

    /**
     * One fixed order, so the same content is the same file. And history from before there was a
     * plan belongs to the first one, as on the phone.
     */
    private fun tidy(d: SyncDoc): SyncDoc {
        val first = d.plans.minOfOrNull { it.id }
        val (loose, settled) = d.log.partition { it.entry.plan == null && first != null }
        val adopted = SyncDoc(log = loose.map { it.copy(entry = it.entry.copy(plan = first)) })
        val all = if (loose.isEmpty()) d else join(d.copy(log = settled), adopted)
        val byKey = compareBy<EntryKey>({ it.date }, { it.plan ?: 0 }, { it.day }, { it.exercise })
        return all.copy(
            plans = all.plans.sortedBy { it.id },
            exercises = all.exercises.sortedBy { it.exercise.id },
            log = all.log.sortedWith(compareBy(byKey) { it.key }),
            deleted = all.deleted.sortedWith(compareBy(byKey) { it.key }),
        )
    }
}
