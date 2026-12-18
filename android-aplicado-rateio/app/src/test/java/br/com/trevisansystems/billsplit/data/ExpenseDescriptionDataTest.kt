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
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.GetSplitAudit
import br.com.trevisansystems.billsplit.domain.usecase.ListExpenseLines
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

/** SDD expense-description: DS-02..DS-04 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ExpenseDescriptionDataTest {

    private lateinit var helper: BillSplitDbHelper

    @Before fun setUp() { helper = inMemoryDb() }

    @After fun tearDown() = helper.close()

    private fun activeId(): Long =
        helper.readableDatabase.rawQuery("SELECT _id FROM splits WHERE active = 1", null).use { it.moveToFirst(); it.getLong(0) }

    @Test
    fun `DS-02 the description is optional, normalized and limited to 140 characters`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val add = AddExpense(expenses, FakeSettings(Currency.BRL), d)

        add("45,00", true, null, description = "  Jantar  ")
        add("15,00", true, null)
        assertEquals(Outcome.Failure(AppError.DESCRIPTION_TOO_LONG), add("5,00", true, null, description = "x".repeat(141)))
        assertEquals(Outcome.Success::class, add("5,00", true, null, description = "y".repeat(140))::class)

        assertEquals(Outcome.Success::class, add("5,00", true, null, description = " " + "z".repeat(139) + " ")::class)
        assertEquals(Outcome.Success::class, add("5,00", true, null, description = "😀".repeat(70))::class)
        assertEquals(Outcome.Failure(AppError.DESCRIPTION_TOO_LONG), add("5,00", true, null, description = "😀".repeat(70) + "a"))
        // Order of validation: amount, description, payer.
        assertEquals(Outcome.Failure(AppError.INVALID_AMOUNT), add("abc", true, null, description = "x".repeat(141)))
        assertEquals(Outcome.Failure(AppError.DESCRIPTION_TOO_LONG), add("5,00", false, null, description = "x".repeat(141)))

        assertEquals(
            listOf("Jantar", null, "y".repeat(140), "z".repeat(139), "😀".repeat(70)),
            ListExpenseLines(expenses, d)().map { it.description },
        )
    }

    @Test
    fun `DS-03 the log keeps the description when added and undone`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val history = SplitHistoryRepositoryImpl(SplitDao(helper))
        AddExpense(expenses, FakeSettings(Currency.BRL), d)("45,00", true, null, description = "Jantar")

        UndoExpense(expenses, d)(ListExpenseLines(expenses, d)().single().id)

        val log = GetSplitAudit(history, d)(activeId()).filter { it.action == AuditAction.EXPENSE_ADDED || it.action == AuditAction.EXPENSE_UNDONE }
        assertEquals(listOf("Jantar", "Jantar"), log.map { it.description })
    }

    @Test
    fun `DS-04 an archived split keeps the descriptions when resumed`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val history = SplitHistoryRepositoryImpl(SplitDao(helper))
        RegisterPerson(PersonRepositoryImpl(PersonDao(helper)), d)("Maria")
        AddExpense(expenses, FakeSettings(Currency.BRL), d)("45,00", true, null, description = "Jantar")
        val previous = activeId()

        StartNewSplit(history, d)()
        RegisterPerson(PersonRepositoryImpl(PersonDao(helper)), d)("Ana")
        ResumeSplit(history, d)(previous)

        assertEquals(listOf("Jantar"), ListExpenseLines(expenses, d)().map { it.description })
    }
}
