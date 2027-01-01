package com.sparkwave.walletatease.demo

import com.sparkwave.walletatease.core.demo.DemoDataSeeder
import com.sparkwave.walletatease.core.domain.collab.CollaborationService
import com.sparkwave.walletatease.core.domain.repository.LedgerRepository
import com.sparkwave.walletatease.core.domain.repository.SaveResult
import com.sparkwave.walletatease.core.model.Entry
import com.sparkwave.walletatease.core.model.LedgerType
import com.sparkwave.walletatease.core.model.MemberRole
import com.sparkwave.walletatease.core.model.trip.SplitResult
import com.sparkwave.walletatease.core.model.trip.SplitRules
import com.sparkwave.walletatease.core.sync.SyncController
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Debug-only seeder behind Settings → Load demo data. Writes through the repository and the
 * collaboration service so the data looks exactly like data a user entered (and syncs the same way).
 */
internal class DebugDemoDataSeeder @Inject constructor(
    private val repository: LedgerRepository,
    private val collaboration: CollaborationService,
    private val sync: SyncController,
    private val clock: Clock,
    private val io: CoroutineDispatcher
) : DemoDataSeeder {

    override suspend fun seed(includeCollaboration: Boolean): Result<Int> = withContext(io) {
        runCatching {
            val today = LocalDate.now(clock)
            val original = repository.activeLedgerId.value
            try {
                var written = seedPersonal(today)
                if (includeCollaboration && sync.isEnabled) {
                    written += seedShared(today)
                    written += seedTrip(today)
                }
                written
            } finally {
                repository.selectLedger(original)
            }
        }
    }

    /**
     * Demo data is month-relative, so dates can't identify it. Instead it counts as loaded when the
     * demo shared ledger or trip exists, or when at least half of the demo personal transactions
     * (matched on category, amount, note and type, ignoring the date) are in the personal ledger.
     * The ledger reads skip deleted rows, so demo data the user deleted doesn't count.
     */
    override suspend fun isLoaded(): Boolean = withContext(io) {
        val ledgers = repository.ledgers.first().getOrThrow()
        val hasDemoLedger = ledgers.any {
            (it.type == LedgerType.SHARED && it.name == DEMO_SHARED_NAME) ||
                (it.type == LedgerType.TRIP && it.name == DEMO_TRIP_NAME)
        }
        if (hasDemoLedger) return@withContext true
        val personal = ledgers.firstOrNull { it.type == LedgerType.PERSONAL } ?: return@withContext false
        val original = repository.activeLedgerId.value
        val entries = try {
            repository.selectLedger(personal.id).getOrThrow()
            repository.ledger.first().getOrThrow().entries
        } finally {
            repository.selectLedger(original)
        }
        val present = entries.map { DemoKey(it.category, it.cents, it.note, it.income) }.toSet()
        val demoKeys = demoPersonal(LocalDate.now(clock)).entries.map { DemoKey(it.category, it.cents, it.note, it.income) }.toSet()
        demoKeys.count { it in present } * 2 >= demoKeys.size
    }

    private data class DemoKey(val category: String, val cents: Long, val note: String, val income: Boolean)

    private suspend fun seedPersonal(today: LocalDate): Int {
        val personal = repository.ledgers.first().getOrThrow().first { it.type == LedgerType.PERSONAL }
        repository.selectLedger(personal.id).getOrThrow()
        val demo = demoPersonal(today)
        val before = repository.ledger.first().getOrThrow().entries.size
        demo.budgets.forEach { (category, cents) -> repository.budget(category, cents).getOrThrow() }
        demo.rules.forEach { repository.saveRule(it).getOrThrow() }
        // Post the rules now: the Home screen only posts once a day, so they could otherwise wait until tomorrow.
        repository.postDue(today).getOrThrow()
        // An entry the rules just posted (the Salary on the 1st) is not written a second time.
        val posted = demo.rules.filter { it.start <= today.toString() }
        demo.entries
            .filterNot { e -> posted.any { it.category == e.category && it.cents == e.cents && it.income == e.income && it.start == e.date } }
            .forEach { repository.save(it, acceptDuplicate = true).getOrThrow() }
        return repository.ledger.first().getOrThrow().entries.size - before
    }

    private suspend fun seedShared(today: LocalDate): Int {
        val id = collaboration.createLedger(LedgerType.SHARED, DEMO_SHARED_NAME, DEMO_SHARED_EMOJI).getOrThrow()
        repository.selectLedger(id).getOrThrow()
        return demoSharedEntries(today).count { repository.save(it, acceptDuplicate = true).getOrThrow() is SaveResult.Saved }
    }

    private suspend fun seedTrip(today: LocalDate): Int {
        val (start, end) = demoTripDates(today)
        val id = collaboration.createLedger(
            type = LedgerType.TRIP,
            name = DEMO_TRIP_NAME,
            emoji = DEMO_TRIP_EMOJI,
            startDate = start.toString(),
            endDate = end.toString()
        ).getOrThrow()
        demoTripParticipants.forEach { (email, name) ->
            collaboration.invite(id, email, MemberRole.EDITOR, name).getOrThrow()
        }
        repository.selectLedger(id).getOrThrow()
        val members = repository.tripMembers.first().getOrThrow()
        check(members.isNotEmpty()) { "Trip has no members" }
        val memberIds = members.map { it.id }
        return demoTripEntries(today).withIndex().count { (index, entry) ->
            saveSplitEqually(entry, payer = memberIds[index % memberIds.size], memberIds)
        }
    }

    private suspend fun saveSplitEqually(entry: Entry, payer: String, memberIds: List<String>): Boolean {
        val splits = (SplitRules.splitEqually(entry.cents, memberIds) as SplitResult.Success).splits
        return repository.saveTripEntry(entry, payer, splits, acceptDuplicate = true).getOrThrow() is SaveResult.Saved
    }
}
