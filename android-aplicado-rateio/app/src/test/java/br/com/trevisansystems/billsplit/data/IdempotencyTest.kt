package br.com.trevisansystems.billsplit.data

import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.dao.SplitDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.SplitHistoryRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.AuditAction
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Expense
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.DeletePerson
import br.com.trevisansystems.billsplit.domain.usecase.GetSplitAudit
import br.com.trevisansystems.billsplit.domain.usecase.ListExpenseLines
import br.com.trevisansystems.billsplit.domain.usecase.ListParticipants
import br.com.trevisansystems.billsplit.domain.usecase.ListSplitHistory
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.ResumeSplit
import br.com.trevisansystems.billsplit.domain.usecase.StartNewSplit
import br.com.trevisansystems.billsplit.domain.usecase.UndoExpense
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SDD input-safety: IS-08, IS-10 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class IdempotencyTest {

    private lateinit var helper: BillSplitDbHelper

    @Before fun setUp() { helper = inMemoryDb() }

    @After fun tearDown() = helper.close()

    private fun activeId(): Long =
        helper.readableDatabase.rawQuery("SELECT _id FROM splits WHERE active = 1", null).use { it.moveToFirst(); it.getLong(0) }

    @Test
    fun `IS-08 the same request stores one expense and logs it once`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val history = SplitHistoryRepositoryImpl(SplitDao(helper))
        val add = AddExpense(expenses, FakeSettings(Currency.BRL), d)

        val first = add("10,00", true, null, "req-1")
        val again = add("10,00", true, null, "req-1")

        assertEquals((first as Outcome.Success<Expense>).value.id, (again as Outcome.Success<Expense>).value.id)
        assertEquals(1, ListExpenseLines(expenses, d)().size)
        assertEquals(1, GetSplitAudit(history, d)(activeId()).count { it.action == AuditAction.EXPENSE_ADDED })
        val replayWithOtherData = add("20,00", true, null, "req-1")
        assertEquals("a replay returns what was stored", 1000L, (replayWithOtherData as Outcome.Success<Expense>).value.amountCents)
        add("10,00", true, null, "req-2")
        assertEquals("a new key is a new expense", 2, ListExpenseLines(expenses, d)().size)
    }

    @Test
    fun `IS-10 every other write can be repeated without a second effect`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val history = SplitHistoryRepositoryImpl(SplitDao(helper))
        val register = RegisterPerson(people, d)
        val maria = (register("Maria") as Outcome.Success<Person>).value
        AddExpense(expenses, FakeSettings(Currency.BRL), d)("30,00", false, maria.id)
        val line = ListExpenseLines(expenses, d)().single()

        assertEquals(Outcome.Failure(AppError.PERSON_ALREADY_REGISTERED), register("maria"))
        assertEquals(listOf("Maria"), ListParticipants(people, d)().map { it.name })

        repeat(2) { assertEquals(Outcome.Success(Unit), DeletePerson(people, d)("Ninguem")) }
        repeat(2) { assertEquals(Outcome.Success(Unit), UndoExpense(expenses, d)(line.id)) }
        assertEquals(1, GetSplitAudit(history, d)(activeId()).count { it.action == AuditAction.EXPENSE_UNDONE })

        val first = activeId()
        repeat(2) { assertEquals(Outcome.Success(Unit), StartNewSplit(history, d)()) }
        assertEquals(listOf(first), ListSplitHistory(history, d)().map { it.id })

        val current = activeId()
        repeat(2) { assertEquals(Outcome.Success(Unit), ResumeSplit(history, d)(current)) }
        assertEquals(current, activeId())
    }
}
