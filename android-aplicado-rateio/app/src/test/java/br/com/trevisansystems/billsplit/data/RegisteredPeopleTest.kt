package br.com.trevisansystems.billsplit.data

import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.domain.PersonName
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.rates.ExchangeRateRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.SplitResult
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import br.com.trevisansystems.billsplit.domain.usecase.DeletePerson
import br.com.trevisansystems.billsplit.domain.usecase.ListParticipants
import br.com.trevisansystems.billsplit.domain.usecase.ListRegisteredNames
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SDD registered-people-list: RP-01, RP-02, RP-13, RP-14, RP-19, RP-20, RP-21 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RegisteredPeopleTest {

    private lateinit var helper: BillSplitDbHelper

    @Before fun setUp() { helper = inMemoryDb() }

    @After fun tearDown() = helper.close()

    @Test
    fun `RP-01 lists the split people ordered by the normalized key`() = runTest {
        // SDD split-history: the list now shows the active split, so the names are registered through the use case.
        val people = PersonRepositoryImpl(PersonDao(helper))
        listOf("Bruna", "Ágata", "alice").forEach { RegisterPerson(people, StandardTestDispatcher(testScheduler))(it) }
        val list = ListRegisteredNames(people, StandardTestDispatcher(testScheduler))

        assertEquals(listOf("Ágata", "alice", "Bruna"), list())
    }

    @Test
    fun `RP-02 empty database lists nobody`() = runTest {
        val list = ListRegisteredNames(PersonRepositoryImpl(PersonDao(helper)), StandardTestDispatcher(testScheduler))

        assertEquals(emptyList<String>(), list())
    }

    @Test
    fun `RP-13 deleting a person turns their own expenses into shared ones and keeps the total`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val settings = FakeSettings(Currency.BRL)
        val register = RegisterPerson(people, d)
        val maria = (register("Maria") as Outcome.Success<Person>).value
        val jose = (register("Jose") as Outcome.Success<Person>).value
        register("Pedro")
        val add = AddExpense(expenses, settings, d)
        add("30,00", false, maria.id)
        add("15,00", true, null)
        add("10,00", false, jose.id)

        assertEquals(Outcome.Success(Unit), DeletePerson(people, d)("maria"))

        assertEquals(listOf("Jose", "Pedro"), ListParticipants(people, d)().map { it.name })
        assertEquals(listOf("Jose", "Pedro"), ListRegisteredNames(people, d)())
        val moved = expenses.all().single { it.amountCents == 3000L }
        assertEquals(true, moved.shared)
        assertEquals(null, moved.payerId)
        val joses = expenses.all().single { it.amountCents == 1000L }
        assertEquals("other payers keep their own expenses", false, joses.shared)
        assertEquals(jose.id, joses.payerId)
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { error("no rate needed") }, MemoryRateCache()) { "2026-12-18" }
        val split = (CalculateSplit(people, expenses, settings, rates, d)() as Outcome.Success<SplitResult>).value
        assertEquals(listOf(3250L, 2250L), split.shares.map { it.amountCents })
        assertEquals(5500L, split.shares.sumOf { it.amountCents })
    }

    @Test
    fun `RP-14 a deleted person leaves the suggestions and can be registered again`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        RegisterPerson(people, d)("Maria")
        DeletePerson(people, d)("Maria")

        assertEquals(emptyList<String>(), SuggestNames(people, d)("ma"))
        assertEquals(Outcome.Success::class, RegisterPerson(people, d)("Maria")::class)
    }

    @Test
    fun `RP-19 deleting an absent name succeeds and changes nothing`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        RegisterPerson(people, d)("Maria")

        assertEquals(Outcome.Success(Unit), DeletePerson(people, d)("Ninguem"))
        assertEquals(listOf("Maria"), ListRegisteredNames(people, d)())
    }

    @Test
    fun `RP-20 a storage failure is reported and rolls everything back`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        RegisterPerson(people, d)("Maria")
        helper.writableDatabase.execSQL("DROP TABLE expenses")

        assertEquals(Outcome.Failure(AppError.STORAGE_FAILURE), DeletePerson(people, d)("Maria"))
        assertEquals(listOf("Maria"), ListRegisteredNames(people, d)())
        assertEquals(listOf("Maria"), ListParticipants(people, d)().map { it.name })
    }

    @Test
    fun `RP-21 deleting the last person keeps the expenses for the next split`() = runTest {
        val d = StandardTestDispatcher(testScheduler)
        val people = PersonRepositoryImpl(PersonDao(helper))
        val expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        val settings = FakeSettings(Currency.BRL)
        val maria = (RegisterPerson(people, d)("Maria") as Outcome.Success<Person>).value
        AddExpense(expenses, settings, d)("30,00", false, maria.id)

        assertEquals(Outcome.Success(Unit), DeletePerson(people, d)("Maria"))

        val rates = ExchangeRateRepositoryImpl(CountingRateSource { error("no rate needed") }, MemoryRateCache()) { "2026-12-18" }
        val split = (CalculateSplit(people, expenses, settings, rates, d)() as Outcome.Success<SplitResult>).value
        assertEquals(emptyList<Any>(), split.shares)
        val kept = expenses.all().single()
        assertEquals(3000L, kept.amountCents)
        assertEquals(true, kept.shared)
        RegisterPerson(people, d)("Pedro")
        val next = (CalculateSplit(people, expenses, settings, rates, d)() as Outcome.Success<SplitResult>).value
        assertEquals(listOf(3000L), next.shares.map { it.amountCents })
    }
}
