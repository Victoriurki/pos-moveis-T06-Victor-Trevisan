package br.com.trevisansystems.billsplit.ui

import androidx.lifecycle.SavedStateHandle
import br.com.trevisansystems.billsplit.data.FakeSettings
import br.com.trevisansystems.billsplit.data.MemoryRateCache
import br.com.trevisansystems.billsplit.data.CountingRateSource
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.inMemoryDb
import br.com.trevisansystems.billsplit.data.rates.ExchangeRateRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import br.com.trevisansystems.billsplit.domain.usecase.GetCurrency
import br.com.trevisansystems.billsplit.domain.usecase.DeletePerson
import br.com.trevisansystems.billsplit.domain.usecase.ListRegisteredNames
import br.com.trevisansystems.billsplit.domain.usecase.ListParticipants
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseViewModel
import br.com.trevisansystems.billsplit.ui.expense.ExpenseEvent
import br.com.trevisansystems.billsplit.ui.people.RegisterEvent
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonViewModel
import br.com.trevisansystems.billsplit.ui.split.ShareRow
import br.com.trevisansystems.billsplit.ui.split.SplitState
import br.com.trevisansystems.billsplit.ui.split.SplitViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** CA-25, CA-26, CA-27, CA-34, CA-35, CA-36 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ViewModelsTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var helper: BillSplitDbHelper
    private lateinit var people: PersonRepositoryImpl
    private lateinit var expenses: ExpenseRepositoryImpl
    private val settings = FakeSettings(Currency.BRL)

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        helper = inMemoryDb()
        people = PersonRepositoryImpl(PersonDao(helper))
        expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
    }

    @After fun tearDown() {
        helper.close()
        Dispatchers.resetMain()
    }

    /** Subscribes like a UI would (B2 of the test review), and collects one-shot events. */
    private fun <T> TestScope.observe(flow: Flow<T>): List<T> {
        val seen = mutableListOf<T>()
        backgroundScope.launch(dispatcher) { flow.collect { seen += it } }
        return seen
    }

    private fun expenseVm(state: SavedStateHandle) =
        AddExpenseViewModel(state, AddExpense(expenses, settings, dispatcher), ListParticipants(people, dispatcher), GetCurrency(settings))

    private fun registerVm(state: SavedStateHandle = SavedStateHandle()) =
        RegisterPersonViewModel(state, RegisterPerson(people, dispatcher), SuggestNames(people, dispatcher), ListRegisteredNames(people, dispatcher), DeletePerson(people, dispatcher))

    @Test
    fun `CA-25 expense form state survives ViewModel recreation`() = runTest(dispatcher) {
        val state = SavedStateHandle()
        val before = expenseVm(state)
        before.onAmountChanged("12,50")
        before.onSharedChanged(true)

        val after = expenseVm(state)
        observe(after.payerEnabled)
        advanceUntilIdle()

        assertEquals("12,50", after.amount.value)
        assertEquals(true, after.shared.value)
        assertFalse(after.payerEnabled.value)
    }

    @Test
    fun `CA-26 typing a name produces suggestions`() = runTest(dispatcher) {
        helper.writableDatabase.execSQL("INSERT INTO allPeople (name, nameKey) VALUES ('Maria da Silva', 'maria da silva')")
        val vm = registerVm()
        observe(vm.suggestions)

        vm.onNameChanged("ma")
        advanceUntilIdle()

        assertEquals(listOf("Maria da Silva"), vm.suggestions.value)
    }

    @Test
    fun `CA-27 assignment example becomes formatted rows and total`() = runTest(dispatcher) {
        val register = RegisterPerson(people, dispatcher)
        assertEquals(Outcome.Success::class, register("Maria da Silva")::class)
        val jose = (register("Jose Pereira") as Outcome.Success).value.id
        assertEquals(Outcome.Success::class, register("Pedro Lima")::class)
        val add = AddExpense(expenses, settings, dispatcher)
        listOf(add("45,00", true, null), add("15,00", true, null), add("10,00", false, jose))
            .forEach { assertEquals(Outcome.Success::class, it::class) }
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { ExchangeRate(5_000_000, "x") }, MemoryRateCache()) { "2026-12-17" }
        val vm = SplitViewModel(CalculateSplit(people, expenses, settings, rates, dispatcher))
        observe(vm.state)

        vm.load()
        advanceUntilIdle()

        assertEquals(
            SplitState.Ready(
                rows = listOf(
                    ShareRow("Maria da Silva", "R$ 20,00"),
                    ShareRow("Jose Pereira", "R$ 30,00"),
                    ShareRow("Pedro Lima", "R$ 20,00"),
                ),
                formattedTotal = "R$ 70,00",
                rate = null,
            ),
            vm.state.value,
        )
    }

    @Test
    fun `CA-34 Empty without participants, Error without rate, Ready with rate label`() = runTest(dispatcher) {
        val offline = ExchangeRateRepositoryImpl(CountingRateSource { throw java.io.IOException("offline") }, MemoryRateCache()) { "2026-12-17" }
        val emptyVm = SplitViewModel(CalculateSplit(people, expenses, settings, offline, dispatcher))
        observe(emptyVm.state)
        emptyVm.load()
        advanceUntilIdle()
        assertEquals(SplitState.Empty, emptyVm.state.value)

        assertEquals(Outcome.Success::class, RegisterPerson(people, dispatcher)("Maria da Silva")::class)
        assertEquals(Outcome.Success::class, AddExpense(expenses, FakeSettings(Currency.USD), dispatcher)("10.00", true, null)::class)
        val errorVm = SplitViewModel(CalculateSplit(people, expenses, settings, offline, dispatcher))
        observe(errorVm.state)
        errorVm.load()
        advanceUntilIdle()
        assertEquals(SplitState.Error(AppError.RATE_UNAVAILABLE), errorVm.state.value)

        val rate = ExchangeRate(5_000_000, "2026-12-17 09:00:00")
        val online = ExchangeRateRepositoryImpl(CountingRateSource { rate }, MemoryRateCache()) { "2026-12-17" }
        val readyVm = SplitViewModel(CalculateSplit(people, expenses, settings, online, dispatcher))
        observe(readyVm.state)
        readyVm.load()
        advanceUntilIdle()
        val ready = readyVm.state.value as SplitState.Ready
        assertEquals(listOf(ShareRow("Maria da Silva", "R$ 50,00")), ready.rows)
        assertEquals(rate, ready.rate)
    }

    @Test
    fun `CA-35 register emits Registered and clears the name, or Error for blank`() = runTest(dispatcher) {
        val vm = registerVm()
        val events = observe(vm.events)

        vm.onNameChanged("  Ana ")
        vm.register()
        advanceUntilIdle()
        assertEquals("", vm.name.value)

        vm.register()
        advanceUntilIdle()

        assertEquals(listOf(RegisterEvent.Registered("Ana"), RegisterEvent.Error(AppError.EMPTY_NAME)), events)
    }

    @Test
    fun `CA-42 double tap on add stores the expense once`() = runTest(dispatcher) {
        val slowIo = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val vm = AddExpenseViewModel(SavedStateHandle(), AddExpense(expenses, settings, slowIo), ListParticipants(people, slowIo), GetCurrency(settings))
        val events = observe(vm.events)
        vm.onAmountChanged("15,00")
        vm.onSharedChanged(true)

        vm.add()
        vm.add()
        advanceUntilIdle()

        val stored = helper.readableDatabase.rawQuery("SELECT COUNT(*) FROM expenses", null).use { it.moveToFirst(); it.getInt(0) }
        assertEquals(1, stored)
        assertEquals(listOf(ExpenseEvent.Added), events)
    }

    @Test
    fun `CA-36 add emits Added and clears the amount, or Error for invalid`() = runTest(dispatcher) {
        val vm = expenseVm(SavedStateHandle())
        val events = observe(vm.events)

        vm.onAmountChanged("15,00")
        vm.onSharedChanged(true)
        vm.add()
        advanceUntilIdle()
        assertEquals("", vm.amount.value)

        vm.onAmountChanged("abc")
        vm.add()
        advanceUntilIdle()

        assertEquals(listOf(ExpenseEvent.Added, ExpenseEvent.Error(AppError.INVALID_AMOUNT)), events)
    }

    @Test
    fun `AM-06 amount input is masked as the user types`() = runTest(dispatcher) {
        val vm = expenseVm(SavedStateHandle())
        advanceUntilIdle()

        assertEquals("0,45", vm.onAmountChanged("4,5."))
        assertEquals("0,45", vm.amount.value)
    }

    @Test
    fun `AM-07 amount is re-masked when the currency changes`() = runTest(dispatcher) {
        val vm = expenseVm(SavedStateHandle())
        advanceUntilIdle()
        vm.onAmountChanged("1234")
        assertEquals("12,34", vm.amount.value)

        settings.value = Currency.USD
        vm.load()
        advanceUntilIdle()

        assertEquals("12.34", vm.amount.value)
    }

    @Test
    fun `RP-03 registered names load and the list toggles`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        val vm = registerVm()
        observe(vm.registered); observe(vm.listOpen)
        advanceUntilIdle()

        assertEquals(listOf("Maria"), vm.registered.value)
        assertFalse(vm.listOpen.value)
        vm.toggleList(); assertTrue(vm.listOpen.value)
        vm.toggleList(); assertFalse(vm.listOpen.value)
    }

    @Test
    fun `RP-04 a successful registration refreshes the list`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        val vm = registerVm()
        observe(vm.registered)
        vm.toggleList()
        advanceUntilIdle()

        vm.onNameChanged("Pedro")
        vm.register()
        advanceUntilIdle()

        assertEquals(listOf("Maria", "Pedro"), vm.registered.value)
    }

    @Test
    fun `RP-05 open list survives ViewModel recreation`() = runTest(dispatcher) {
        val state = SavedStateHandle()
        registerVm(state).toggleList()

        val after = registerVm(state)
        advanceUntilIdle()

        assertTrue(after.listOpen.value)
    }

    @Test
    fun `RP-15 delete emits Deleted and refreshes the list`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        RegisterPerson(people, dispatcher)("Pedro")
        val vm = registerVm()
        observe(vm.registered)
        val events = observe(vm.events)
        advanceUntilIdle()

        vm.delete("Maria")
        advanceUntilIdle()

        assertEquals(listOf<RegisterEvent>(RegisterEvent.Deleted("Maria")), events)
        assertEquals(listOf("Pedro"), vm.registered.value)
    }
}
