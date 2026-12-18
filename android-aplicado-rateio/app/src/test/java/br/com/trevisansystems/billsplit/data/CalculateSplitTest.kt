package br.com.trevisansystems.billsplit.data

import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.rates.ExchangeRateRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.SplitResult
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** CA-22, CA-23, CA-24 */
@RunWith(RobolectricTestRunner::class)
class CalculateSplitTest {

    private lateinit var helper: BillSplitDbHelper
    private lateinit var people: PersonRepositoryImpl
    private lateinit var expenses: ExpenseRepositoryImpl

    @Before fun setUp() {
        helper = inMemoryDb()
        people = PersonRepositoryImpl(PersonDao(helper))
        expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
    }

    @After fun tearDown() { helper.close() }

    /** Assignment example: dinner 45 + shared drink 15 + Jose's drink 10, all entered in BRL. */
    private suspend fun seedAssignmentExample(d: CoroutineDispatcher) {
        val register = RegisterPerson(people, d)
        assertEquals("Maria da Silva", (register("Maria da Silva") as Outcome.Success).value.name)
        val jose = (register("Jose Pereira") as Outcome.Success).value.id
        assertEquals("Pedro Lima", (register("Pedro Lima") as Outcome.Success).value.name)
        val add = AddExpense(expenses, FakeSettings(Currency.BRL), d)
        assertEquals(Outcome.Success::class, add("45,00", true, null)::class)
        assertEquals(Outcome.Success::class, add("15,00", true, null)::class)
        assertEquals(Outcome.Success::class, add("10,00", false, jose)::class)
    }

    @Test
    fun `CA-22 same currency splits without asking for a rate`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        seedAssignmentExample(d)
        val source = CountingRateSource { ExchangeRate(5_000_000, "2026-12-17 09:00:00") }
        val rates = ExchangeRateRepositoryImpl(source, MemoryRateCache()) { "2026-12-17" }

        val result = (CalculateSplit(people, expenses, FakeSettings(Currency.BRL), rates, d)() as Outcome.Success<SplitResult>).value

        assertEquals(Currency.BRL, result.currency)
        assertEquals(listOf(2000L, 3000L, 2000L), result.shares.map { it.amountCents })
        assertNull(result.rateUsed)
        assertEquals(0, source.calls)
    }

    @Test
    fun `CA-23 displays in USD converting each expense before splitting`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        seedAssignmentExample(d)
        val rate = ExchangeRate(5_000_000, "2026-12-17 09:00:00")
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { rate }, MemoryRateCache()) { "2026-12-17" }

        val result = (CalculateSplit(people, expenses, FakeSettings(Currency.USD), rates, d)() as Outcome.Success<SplitResult>).value

        assertEquals(Currency.USD, result.currency)
        assertEquals(listOf(400L, 600L, 400L), result.shares.map { it.amountCents })
        assertEquals(1400L, result.shares.sumOf { it.amountCents })
        assertEquals(rate, result.rateUsed)
    }

    @Test
    fun `CA-24 foreign expense without any rate is RATE_UNAVAILABLE`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        assertEquals(Outcome.Success::class, RegisterPerson(people, d)("Maria da Silva")::class)
        assertEquals(Outcome.Success::class, AddExpense(expenses, FakeSettings(Currency.USD), d)("10.00", true, null)::class)
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { throw IOException("offline") }, MemoryRateCache()) { "2026-12-17" }

        assertEquals(
            Outcome.Failure(AppError.RATE_UNAVAILABLE),
            CalculateSplit(people, expenses, FakeSettings(Currency.BRL), rates, d)(),
        )
    }
}
