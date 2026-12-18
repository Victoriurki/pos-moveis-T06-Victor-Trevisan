package br.com.trevisansystems.billsplit.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.dao.SplitDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.rates.ExchangeRateRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.SplitHistoryRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.AuditAction
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.SplitResult
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import br.com.trevisansystems.billsplit.domain.usecase.DeletePerson
import br.com.trevisansystems.billsplit.domain.usecase.GetSplitAudit
import br.com.trevisansystems.billsplit.domain.usecase.ListExpenseLines
import br.com.trevisansystems.billsplit.domain.usecase.ListParticipants
import br.com.trevisansystems.billsplit.domain.usecase.ListRegisteredNames
import br.com.trevisansystems.billsplit.domain.usecase.ListSplitHistory
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.ResumeSplit
import br.com.trevisansystems.billsplit.domain.usecase.StartNewSplit
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import br.com.trevisansystems.billsplit.domain.usecase.UndoExpense
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SDD split-history: HS-01..HS-08, HS-05b, HS-05c, HS-18..HS-20 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SplitHistoryTest {

    private lateinit var helper: BillSplitDbHelper

    @Before fun setUp() { helper = inMemoryDb() }

    @After fun tearDown() = helper.close()

    /** Wires every use case over the same database. */
    private inner class App(scope: TestScope) {
        val d = StandardTestDispatcher(scope.testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val history = SplitHistoryRepositoryImpl(SplitDao(helper))
        val settings = FakeSettings(Currency.BRL)
        val register = RegisterPerson(people, d)
        val add = AddExpense(expenses, settings, d)
        val lines = ListExpenseLines(expenses, d)
        val undo = UndoExpense(expenses, d)
        val summaries = ListSplitHistory(history, d)
        val audit = GetSplitAudit(history, d)
        val startNew = StartNewSplit(history, d)
        val resume = ResumeSplit(history, d)
        private val rates = ExchangeRateRepositoryImpl(CountingRateSource { error("no rate needed") }, MemoryRateCache()) { "2026-12-18" }

        suspend fun split(): List<Pair<String, Long>> =
            (CalculateSplit(people, expenses, settings, rates, d)() as Outcome.Success<SplitResult>).value
                .shares.map { it.person.name to it.amountCents }

        suspend fun person(name: String) = (register(name) as Outcome.Success<Person>).value

        /** Example of the assignment: Maria 20, José 30, Pedro 20. Returns the id of Jose's 10,00. */
        suspend fun example(): Long {
            person("Maria"); val jose = person("José"); person("Pedro")
            add("45,00", true, null)
            add("15,00", true, null)
            add("10,00", false, jose.id)
            return lines().single { it.amountCents == 1000L }.id
        }

        fun activeId(): Long =
            helper.readableDatabase.rawQuery("SELECT _id FROM splits WHERE active = 1", null).use { it.moveToFirst(); it.getLong(0) }
    }

    @Test
    fun `HS-01 a fresh database has one active split and an empty log`() = runTest {
        val app = App(this)
        assertEquals(1, helper.readableDatabase.count("splits"))
        assertEquals(emptyList<Any>(), app.audit(app.activeId()))
        assertEquals("an empty active split is not listed", emptyList<Any>(), app.summaries())
    }

    @Test
    fun `HS-02 every action is logged in order for the active split`() = runTest {
        val app = App(this)
        app.person("Maria")
        val jose = app.person("José")
        app.add("45,00", true, null)
        app.add("10,00", false, jose.id)
        DeletePerson(app.people, app.d)("Maria")

        val log = app.audit(app.activeId()).map { Triple(it.action, it.personName, it.amountCents) }
        assertEquals(
            listOf(
                Triple(AuditAction.PERSON_ADDED, "Maria", null),
                Triple(AuditAction.PERSON_ADDED, "José", null),
                Triple(AuditAction.EXPENSE_ADDED, null, 4500L),
                Triple(AuditAction.EXPENSE_ADDED, "José", 1000L),
                Triple(AuditAction.PERSON_REMOVED, "Maria", null),
            ),
            log,
        )
        val shared = app.audit(app.activeId())[2]
        assertEquals(Currency.BRL, shared.currency)
        assertEquals(true, shared.shared)
    }

    @Test
    fun `HS-03 undoing an expense takes it out of the split and logs it`() = runTest {
        val app = App(this)
        val joseTen = app.example()

        assertEquals(Outcome.Success(Unit), app.undo(joseTen))

        assertEquals(listOf("Maria" to 2000L, "José" to 2000L, "Pedro" to 2000L), app.split())
        assertEquals(listOf(4500L, 1500L), app.lines().map { it.amountCents })
        val last = app.audit(app.activeId()).last()
        assertEquals(AuditAction.EXPENSE_UNDONE, last.action)
        assertEquals(1000L, last.amountCents)
        assertEquals("José", last.personName)
        assertEquals(Outcome.Success(Unit), app.undo(999))
    }

    @Test
    fun `HS-04 a new split starts empty, keeps suggestions and archives the previous one`() = runTest {
        val app = App(this)
        app.example()
        val previous = app.activeId()

        assertEquals(Outcome.Success(Unit), app.startNew())

        assertEquals(emptyList<Any>(), ListParticipants(app.people, app.d)())
        assertEquals(emptyList<Any>(), app.lines())
        assertEquals(emptyList<String>(), ListRegisteredNames(app.people, app.d)())
        assertEquals(listOf("Maria"), SuggestNames(app.people, app.d)("ma"))
        val all = app.summaries()
        assertEquals("the new split is empty, so only the archived one is listed", listOf(previous), all.map { it.id })
        val old = all.single { it.id == previous }
        assertEquals(false, old.active)
        assertEquals(3, old.people)
        assertEquals(mapOf(Currency.BRL to 7000L), old.totals)
        assertEquals(AuditAction.SPLIT_ARCHIVED, app.audit(previous).last().action)
        assertEquals(listOf(AuditAction.SPLIT_STARTED), app.audit(app.activeId()).map { it.action })
    }

    @Test
    fun `HS-05 resuming restores people, payers and the split, and archives the current one`() = runTest {
        val app = App(this)
        app.example()
        val previous = app.activeId()
        val oldLog = app.audit(previous)
        app.startNew()
        val newer = app.activeId()
        val ana = app.person("Ana")
        app.settings.value = Currency.USD
        app.add("5.00", false, ana.id)
        app.settings.value = Currency.BRL

        assertEquals(Outcome.Success(Unit), app.resume(previous))

        assertEquals(previous, app.activeId())
        assertEquals(listOf("Maria", "José", "Pedro"), ListParticipants(app.people, app.d)().map { it.name })
        assertEquals(listOf("Maria" to 2000L, "José" to 3000L, "Pedro" to 2000L), app.split())
        val archived = app.summaries().single { it.id == newer }
        assertEquals(1, archived.people)
        assertEquals(mapOf(Currency.USD to 500L), archived.totals)
        val log = app.audit(previous)
        assertEquals(oldLog, log.take(oldLog.size))
        assertEquals(AuditAction.SPLIT_RESUMED, log.last().action)
    }

    @Test
    fun `HS-06 resuming the active or an unknown split changes nothing`() = runTest {
        val app = App(this)
        app.example()
        val active = app.activeId()
        val logSize = app.audit(active).size

        assertEquals(Outcome.Success(Unit), app.resume(active))
        assertEquals(Outcome.Success(Unit), app.resume(999))

        assertEquals(1, app.summaries().size)
        assertEquals(logSize, app.audit(active).size)
        assertEquals(listOf("Maria" to 2000L, "José" to 3000L, "Pedro" to 2000L), app.split())
    }

    @Test
    fun `HS-07 a v2 database upgrades with its data as the active split`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("v2-to-v3.db").also { it.parentFile?.mkdirs(); it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v2 ->
            v2.execSQL("CREATE TABLE allPeople (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE)")
            v2.execSQL("CREATE TABLE peopleToSplit (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE)")
            v2.execSQL(
                "CREATE TABLE expenses (_id INTEGER PRIMARY KEY AUTOINCREMENT, amountCents INTEGER NOT NULL CHECK (amountCents > 0), " +
                    "currency TEXT NOT NULL CHECK (currency IN ('BRL','USD')), shared INTEGER NOT NULL CHECK (shared IN (0,1)), " +
                    "payerId INTEGER REFERENCES peopleToSplit(_id), " +
                    "CHECK ((shared = 1 AND payerId IS NULL) OR (shared = 0 AND payerId IS NOT NULL)))",
            )
            listOf("allPeople", "peopleToSplit").forEach { table ->
                v2.execSQL("ALTER TABLE $table ADD COLUMN nameKey TEXT NOT NULL DEFAULT ''")
            }
            v2.execSQL("CREATE UNIQUE INDEX idx_allPeople_nameKey ON allPeople(nameKey)")
            v2.execSQL("CREATE UNIQUE INDEX idx_peopleToSplit_nameKey ON peopleToSplit(nameKey)")
            v2.execSQL("INSERT INTO allPeople (name, nameKey) VALUES ('Maria', 'maria'), ('Jose', 'jose')")
            v2.execSQL("INSERT INTO peopleToSplit (name, nameKey) VALUES ('Maria', 'maria'), ('Jose', 'jose')")
            v2.execSQL("INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES (4500, 'BRL', 1, NULL), (1000, 'BRL', 0, 2)")
            v2.version = 2
        }

        val helper = BillSplitDbHelper(context, "v2-to-v3.db")
        val db = helper.writableDatabase
        assertEquals(5, db.version) // SDD expense-description: latest schema
        assertEquals(1, db.rawQuery("SELECT COUNT(*) FROM splits WHERE active = 1", null).use { it.moveToFirst(); it.getInt(0) })
        assertEquals(listOf("Maria", "Jose"), db.names("peopleToSplit"))
        assertEquals(2, db.count("expenses"))
        assertEquals(listOf(null, 2L), db.rawQuery("SELECT payerId FROM expenses ORDER BY _id", null).use { c ->
            buildList { while (c.moveToNext()) add(if (c.isNull(0)) null else c.getLong(0)) }
        })
        val migrated = kotlinx.coroutines.runBlocking { SplitHistoryRepositoryImpl(SplitDao(helper)).summaries() }.single()
        assertEquals(2, migrated.people)
        assertEquals(mapOf(Currency.BRL to 5500L), migrated.totals)
        assertEquals(emptyList<Any>(), kotlinx.coroutines.runBlocking { SplitHistoryRepositoryImpl(SplitDao(helper)).audit(migrated.id) })
        val fresh = inMemoryDb()
        assertEquals(schemaOf(fresh.readableDatabase), schemaOf(db))
        fresh.close()
        helper.close()
        file.delete()
    }

    @Test
    fun `HS-08 a failing new split rolls everything back`() = runTest {
        val app = App(this)
        app.example()
        val active = app.activeId()
        // Fails at the very last step (creating the new split): everything before it must roll back.
        helper.writableDatabase.execSQL("CREATE TRIGGER boom BEFORE INSERT ON splits BEGIN SELECT RAISE(ABORT, 'boom'); END")

        assertEquals(Outcome.Failure(AppError.STORAGE_FAILURE), app.startNew())

        assertEquals(listOf("Maria", "José", "Pedro"), ListParticipants(app.people, app.d)().map { it.name })
        assertEquals(3, app.lines().size)
        assertEquals(active, app.summaries().single().id)
        assertTrue(app.summaries().single().active)
        assertTrue(app.audit(active).none { it.action == AuditAction.SPLIT_ARCHIVED })
        assertEquals(0, helper.readableDatabase.count("splitPeople"))
        assertEquals(0, helper.readableDatabase.count("splitExpenses"))
    }

    @Test
    fun `HS-05b undo, archive, resume and archive again keeps one clean snapshot`() = runTest {
        val app = App(this)
        val joseTen = app.example()
        app.undo(joseTen)
        val previous = app.activeId()
        app.startNew()

        assertEquals(Outcome.Success(Unit), app.resume(previous))
        assertEquals(listOf("Maria" to 2000L, "José" to 2000L, "Pedro" to 2000L), app.split())
        assertEquals(Outcome.Success(Unit), app.startNew())

        val old = app.summaries().single { it.id == previous }
        assertEquals(3, old.people)
        assertEquals(mapOf(Currency.BRL to 6000L), old.totals)
        assertTrue(app.audit(previous).any { it.action == AuditAction.EXPENSE_UNDONE })
        assertEquals(2, helper.readableDatabase.count("splitExpenses"))
    }

    @Test
    fun `HS-05c totals keep each currency apart`() = runTest {
        val app = App(this)
        app.person("Maria")
        app.add("10,00", true, null)
        app.settings.value = Currency.USD
        app.add("3.50", true, null)
        val previous = app.activeId()

        app.startNew()

        assertEquals(mapOf(Currency.BRL to 1000L, Currency.USD to 350L), app.summaries().single { it.id == previous }.totals)
    }

    @Test
    fun `HS-18 a failing audit write rolls back the action itself`() = runTest {
        val app = App(this)
        val joseTen = app.example()
        helper.writableDatabase.execSQL("CREATE TRIGGER boom BEFORE INSERT ON auditLog BEGIN SELECT RAISE(ABORT, 'boom'); END")

        assertTrue(app.register("Ana") is Outcome.Failure)
        assertTrue(app.undo(joseTen) is Outcome.Failure)

        assertEquals(listOf("Maria", "José", "Pedro"), ListParticipants(app.people, app.d)().map { it.name })
        assertEquals(3, app.lines().size)
    }

    @Test
    fun `HS-19 history lists the newest split first`() = runTest {
        val app = App(this)
        app.person("Ana"); app.startNew()
        app.person("Bia"); app.startNew()
        app.person("Caio")

        val ids = app.summaries().map { it.id }
        assertEquals(ids.sortedDescending(), ids)
        assertEquals(3, ids.size)
    }

    @Test
    fun `HS-20 resuming brings back a person deleted in between, suggestions included`() = runTest {
        val app = App(this)
        app.example()
        val previous = app.activeId()
        app.startNew()
        app.person("Maria")
        DeletePerson(app.people, app.d)("Maria")
        assertEquals(emptyList<String>(), SuggestNames(app.people, app.d)("mar"))

        app.resume(previous)

        assertEquals(listOf("Maria", "José", "Pedro"), ListParticipants(app.people, app.d)().map { it.name })
        assertEquals(listOf("Maria"), SuggestNames(app.people, app.d)("mar"))
    }

    @Test
    fun `HS-21 a new split from an empty one does nothing`() = runTest {
        val app = App(this)
        val active = app.activeId()

        assertEquals(Outcome.Success(Unit), app.startNew())

        assertEquals(active, app.activeId())
        assertEquals(1, helper.readableDatabase.count("splits"))
        assertEquals(0, helper.readableDatabase.count("splitPeople"))
        assertEquals(emptyList<Any>(), app.audit(active))
    }

    @Test
    fun `HS-22 leaving an empty split discards it with its log`() = runTest {
        val app = App(this)
        app.example()
        val previous = app.activeId()
        app.startNew()
        val empty = app.activeId()
        app.person("Ana")
        DeletePerson(app.people, app.d)("Ana")

        app.resume(previous)

        assertEquals(listOf(previous), app.summaries().map { it.id })
        assertEquals(0, helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM splits WHERE _id = ?", arrayOf(empty.toString())).use { it.moveToFirst(); it.getInt(0) })
        assertEquals(emptyList<Any>(), app.audit(empty))
    }

    @Test
    fun `HS-23 numbers follow the listed splits without gaps`() = runTest {
        val app = App(this)
        app.person("Ana"); app.startNew()      // #1 archived
        app.startNew()                         // empty: nothing happens
        val second = app.activeId()
        app.person("Bia"); app.startNew()      // #2 archived
        app.resume(second)                     // leaves an empty split behind: discarded

        assertEquals(listOf(2, 1), app.summaries().map { it.number })
    }

    private fun schemaOf(db: SQLiteDatabase): List<String> =
        db.rawQuery(
            "SELECT type || ' ' || name || ' ' || IFNULL(sql, '') FROM sqlite_master " +
                "WHERE type IN ('table','index','trigger','view') AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata' ORDER BY name",
            null,
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0).replace(Regex("\\s+"), "")) } }
}
