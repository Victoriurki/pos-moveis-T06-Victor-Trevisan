package br.com.trevisansystems.billsplit.data

import android.database.sqlite.SQLiteConstraintException
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** CA-13, CA-14, CA-15, CA-16 */
@RunWith(RobolectricTestRunner::class)
class ExpensesTest {

    private lateinit var helper: BillSplitDbHelper

    @Before fun setUp() { helper = inMemoryDb() }
    @After fun tearDown() { helper.close() }

    private data class Row(val amountCents: Long, val currency: String, val shared: Int, val payerId: Long?)

    private fun rows(): List<Row> =
        helper.readableDatabase.rawQuery("SELECT amountCents, currency, shared, payerId FROM expenses ORDER BY _id", null).use { c ->
            buildList {
                while (c.moveToNext()) add(Row(c.getLong(0), c.getString(1), c.getInt(2), if (c.isNull(3)) null else c.getLong(3)))
            }
        }

    private suspend fun person(name: String, d: CoroutineDispatcher): Long =
        (RegisterPerson(PersonRepositoryImpl(PersonDao(helper)), d)(name) as Outcome.Success).value.id

    private fun addExpense(settings: FakeSettings, d: CoroutineDispatcher) =
        AddExpense(ExpenseRepositoryImpl(ExpenseDao(helper)), settings, d)

    @Test
    fun `CA-13 shared expense ignores the payer and stores NULL in BRL`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val id = person("Maria da Silva", d)

        val outcome = addExpense(FakeSettings(Currency.BRL), d)("15,00", shared = true, payerId = id)

        assertTrue(outcome is Outcome.Success)
        assertEquals(listOf(Row(1500, "BRL", 1, null)), rows())
    }

    @Test
    fun `CA-14 individual expense in USD stores the payer and the currency`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val jose = person("Jose Pereira", d)

        val outcome = addExpense(FakeSettings(Currency.USD), d)("10.00", shared = false, payerId = jose)

        assertTrue(outcome is Outcome.Success)
        assertEquals(listOf(Row(1000, "USD", 0, jose)), rows())
    }

    @Test
    fun `CA-15 invalid amount and missing payer fail without writing`() = runTest {
        val add = addExpense(FakeSettings(Currency.BRL), StandardTestDispatcher(testScheduler))

        assertEquals(Outcome.Failure(AppError.INVALID_AMOUNT), add("abc", shared = true, payerId = null))
        assertEquals(Outcome.Failure(AppError.PAYER_REQUIRED), add("10", shared = false, payerId = null))
        assertEquals(0, helper.readableDatabase.count("expenses"))
    }

    @Test
    fun `CA-16 schema has the three tables and CHECK and FK reject bad rows`() {
        val db = helper.writableDatabase
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
            buildSet { while (c.moveToNext()) add(c.getString(0)) }
        }
        assertTrue(tables.containsAll(setOf("allPeople", "peopleToSplit", "expenses")))

        db.execSQL("INSERT INTO peopleToSplit (name, nameKey) VALUES ('Maria da Silva', 'maria da silva')")
        val rejected = listOf(
            "INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES (100, 'BRL', 1, 1)",
            "INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES (100, 'BRL', 0, NULL)",
            "INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES (0, 'BRL', 1, NULL)",
            "INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES (100, 'BRL', 0, 999)",
            "INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES (100, 'EUR', 1, NULL)",
        )
        rejected.forEach { sql ->
            try {
                db.execSQL(sql)
                throw AssertionError("should be rejected: $sql")
            } catch (expected: SQLiteConstraintException) {
                // CHECK or FOREIGN KEY
            }
        }
        assertEquals(0, db.count("expenses"))
    }
}
