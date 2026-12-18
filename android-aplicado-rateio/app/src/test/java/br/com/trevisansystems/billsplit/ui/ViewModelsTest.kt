package br.com.trevisansystems.billsplit.ui

import br.com.trevisansystems.billsplit.data.dao.SplitDao
import br.com.trevisansystems.billsplit.data.repository.SplitHistoryRepositoryImpl
import br.com.trevisansystems.billsplit.domain.usecase.ListExpenseLines
import br.com.trevisansystems.billsplit.domain.usecase.UndoExpense
import br.com.trevisansystems.billsplit.domain.usecase.StartNewSplit
import br.com.trevisansystems.billsplit.domain.usecase.ListSplitHistory
import br.com.trevisansystems.billsplit.domain.usecase.GetSplitAudit
import br.com.trevisansystems.billsplit.domain.usecase.ResumeSplit
import br.com.trevisansystems.billsplit.domain.AuditAction
import br.com.trevisansystems.billsplit.domain.Expense
import br.com.trevisansystems.billsplit.domain.ExpenseRepository
import br.com.trevisansystems.billsplit.domain.AuditEntry
import br.com.trevisansystems.billsplit.domain.SplitSummary
import br.com.trevisansystems.billsplit.domain.SplitHistoryRepository
import br.com.trevisansystems.billsplit.ui.history.HistoryEvent
import br.com.trevisansystems.billsplit.ui.history.HistoryViewModel
import br.com.trevisansystems.billsplit.ui.expense.ExpenseEvent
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
import br.com.trevisansystems.billsplit.ui.people.RegisterEvent
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonViewModel
import br.com.trevisansystems.billsplit.ui.split.ShareRow
import br.com.trevisansystems.billsplit.ui.split.SplitEvent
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

/** CA-25, CA-26, CA-27, CA-34, CA-35, CA-36; RP-03..05, RP-15; HS-09..11 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ViewModelsTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var helper: BillSplitDbHelper
    private lateinit var people: PersonRepositoryImpl
    private lateinit var expenses: ExpenseRepositoryImpl
    private lateinit var history: SplitHistoryRepositoryImpl
    private val settings = FakeSettings(Currency.BRL)

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        helper = inMemoryDb()
        people = PersonRepositoryImpl(PersonDao(helper))
        expenses = ExpenseRepositoryImpl(ExpenseDao(helper))
        history = SplitHistoryRepositoryImpl(SplitDao(helper))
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
        AddExpenseViewModel(state, AddExpense(expenses, settings, dispatcher), ListParticipants(people, dispatcher), GetCurrency(settings), ListExpenseLines(expenses, dispatcher), UndoExpense(expenses, dispatcher))

    private fun splitVm(calculate: CalculateSplit, state: SavedStateHandle = SavedStateHandle()) =
        SplitViewModel(state, calculate, StartNewSplit(history, dispatcher))

    private fun historyVm(state: SavedStateHandle = SavedStateHandle()) =
        HistoryViewModel(state, ListSplitHistory(history, dispatcher), GetSplitAudit(history, dispatcher), ResumeSplit(history, dispatcher))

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
        val vm = splitVm(CalculateSplit(people, expenses, settings, rates, dispatcher))
        observe(vm.state)

        vm.load()
        advanceUntilIdle()

        // SDD share-breakdown: rows also carry the breakdown, so compare what this CA is about.
        val ready = vm.state.value as SplitState.Ready
        assertEquals(
            listOf("Maria da Silva" to "R$ 20,00", "Jose Pereira" to "R$ 30,00", "Pedro Lima" to "R$ 20,00"),
            ready.rows.map { it.name to it.formattedAmount },
        )
        assertEquals("R$ 70,00", ready.formattedTotal)
        assertEquals(null, ready.rate)
    }

    @Test
    fun `CA-34 Empty without participants, Error without rate, Ready with rate label`() = runTest(dispatcher) {
        val offline = ExchangeRateRepositoryImpl(CountingRateSource { throw java.io.IOException("offline") }, MemoryRateCache()) { "2026-12-17" }
        val emptyVm = splitVm(CalculateSplit(people, expenses, settings, offline, dispatcher))
        observe(emptyVm.state)
        emptyVm.load()
        advanceUntilIdle()
        assertEquals(SplitState.Empty, emptyVm.state.value)

        assertEquals(Outcome.Success::class, RegisterPerson(people, dispatcher)("Maria da Silva")::class)
        assertEquals(Outcome.Success::class, AddExpense(expenses, FakeSettings(Currency.USD), dispatcher)("10.00", true, null)::class)
        val errorVm = splitVm(CalculateSplit(people, expenses, settings, offline, dispatcher))
        observe(errorVm.state)
        errorVm.load()
        advanceUntilIdle()
        assertEquals(SplitState.Error(AppError.RATE_UNAVAILABLE), errorVm.state.value)

        val rate = ExchangeRate(5_000_000, "2026-12-17 09:00:00")
        val online = ExchangeRateRepositoryImpl(CountingRateSource { rate }, MemoryRateCache()) { "2026-12-17" }
        val readyVm = splitVm(CalculateSplit(people, expenses, settings, online, dispatcher))
        observe(readyVm.state)
        readyVm.load()
        advanceUntilIdle()
        val ready = readyVm.state.value as SplitState.Ready
        assertEquals(listOf("Maria da Silva" to "R$ 50,00"), ready.rows.map { it.name to it.formattedAmount })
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
        val vm = AddExpenseViewModel(SavedStateHandle(), AddExpense(expenses, settings, slowIo), ListParticipants(people, slowIo), GetCurrency(settings), ListExpenseLines(expenses, slowIo), UndoExpense(expenses, slowIo))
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

    @Test
    fun `HS-09 a new split empties the split screen`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        AddExpense(expenses, settings, dispatcher)("10,00", true, null)
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { error("no rate needed") }, MemoryRateCache()) { "2026-12-18" }
        val vm = splitVm(CalculateSplit(people, expenses, settings, rates, dispatcher))
        observe(vm.state)
        vm.load()
        advanceUntilIdle()
        assertTrue(vm.state.value is SplitState.Ready)

        val events = observe(vm.events)

        vm.startNew()
        advanceUntilIdle()

        assertEquals(listOf<SplitEvent>(SplitEvent.NewSplitStarted), events)
    }

    @Test
    fun `HS-10 the expense list follows adds and undos`() = runTest(dispatcher) {
        val vm = expenseVm(SavedStateHandle())
        observe(vm.expenses)
        val events = observe(vm.events)
        vm.onAmountChanged("1000")
        vm.onSharedChanged(true)
        vm.add()
        advanceUntilIdle()
        assertEquals(listOf(1000L), vm.expenses.value.map { it.amountCents })

        vm.undo(vm.expenses.value.single().id)
        advanceUntilIdle()

        assertEquals(emptyList<Any>(), vm.expenses.value)
        assertEquals(ExpenseEvent.Undone, events.last())
    }

    @Test
    fun `HS-11 history loads, expands a log and resumes`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        StartNewSplit(history, dispatcher)()
        val vm = historyVm()
        observe(vm.summaries); observe(vm.expandedAudit)
        val events = observe(vm.events)
        advanceUntilIdle()
        assertEquals(1, vm.summaries.value.size)
        val archived = vm.summaries.value.single { !it.active }

        vm.toggle(archived.id)
        advanceUntilIdle()
        assertEquals(archived.id, vm.expandedId.value)
        assertEquals(AuditAction.PERSON_ADDED, vm.expandedAudit.value.first().action)

        vm.resume(archived.id)
        advanceUntilIdle()
        assertEquals(HistoryEvent.Resumed(archived.id), events.last())
        assertEquals(archived.id, vm.summaries.value.single { it.active }.id)
    }

    /** Audit reads that answer in the order the test chooses (SDD split-history HS-26). */
    private class SlowAudit(private val delays: Map<Long, Long>) : SplitHistoryRepository {
        override suspend fun summaries(): List<SplitSummary> = emptyList()
        override suspend fun audit(splitId: Long): List<AuditEntry> {
            kotlinx.coroutines.delay(delays.getValue(splitId))
            return listOf(AuditEntry("2026-12-18 10:00:00", AuditAction.PERSON_ADDED, "of-$splitId", null, null, null))
        }
        override suspend fun startNew(): Outcome<Unit> = Outcome.Success(Unit)
        override suspend fun resume(splitId: Long): Outcome<Unit> = Outcome.Success(Unit)
    }

    @Test
    fun `HS-26 a slow log of a split closed meanwhile never shows under another one`() = runTest(dispatcher) {
        val repo = SlowAudit(mapOf(1L to 500L, 2L to 10L))
        val io = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val vm = HistoryViewModel(SavedStateHandle(), ListSplitHistory(repo, io), GetSplitAudit(repo, io), ResumeSplit(repo, io))
        val seen = observe(vm.expandedAudit)
        advanceUntilIdle()

        vm.toggle(1L)
        vm.toggle(2L)
        advanceUntilIdle()

        assertEquals(2L, vm.expandedId.value)
        assertEquals(listOf("of-2"), vm.expandedAudit.value.map { it.personName })
        assertTrue("the log of split 1 was never shown", seen.flatten().none { it.personName == "of-1" })
    }

    @Test
    fun `IS-06 a double tap on register registers once without an error`() = runTest(dispatcher) {
        val slowIo = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val vm = RegisterPersonViewModel(
            SavedStateHandle(), RegisterPerson(people, slowIo), SuggestNames(people, slowIo),
            ListRegisteredNames(people, slowIo), DeletePerson(people, slowIo),
        )
        val events = observe(vm.events)
        vm.onNameChanged("Ana")
        advanceUntilIdle()

        vm.register()
        vm.register()
        advanceUntilIdle()

        assertEquals(listOf<RegisterEvent>(RegisterEvent.Registered("Ana")), events)
        assertEquals(listOf("Ana"), ListParticipants(people, dispatcher)().map { it.name })
    }

    /** Records the key every add receives; fails on demand (SDD input-safety IS-09). */
    private class KeyRecorder(private val real: ExpenseRepository) : ExpenseRepository by real {
        val keys = mutableListOf<String?>()
        var fail = false
        val descriptions = mutableListOf<String?>()
        override suspend fun add(amountCents: Long, currency: Currency, shared: Boolean, payerId: Long?, requestId: String?, description: String?): Outcome<Expense> {
            keys += requestId
            descriptions += description
            return if (fail) Outcome.Failure(AppError.STORAGE_FAILURE) else real.add(amountCents, currency, shared, payerId, requestId, description)
        }
    }

    @Test
    fun `IS-09 the request key reaches the store, survives recreation, stays on failure and changes after success`() = runTest(dispatcher) {
        val recorder = KeyRecorder(expenses)
        val state = SavedStateHandle()
        fun vm() = AddExpenseViewModel(
            state, AddExpense(recorder, settings, dispatcher), ListParticipants(people, dispatcher), GetCurrency(settings),
            ListExpenseLines(expenses, dispatcher), UndoExpense(expenses, dispatcher),
        )
        val first = vm()
        first.onAmountChanged("1000")
        first.onSharedChanged(true)
        val key = first.requestId
        val again = vm()
        assertEquals("the key survives recreation", key, again.requestId)

        recorder.fail = true
        again.add()
        advanceUntilIdle()
        assertEquals(listOf<String?>(key), recorder.keys)
        assertEquals("a failure keeps the key for the retry", key, again.requestId)

        recorder.fail = false
        again.add()
        advanceUntilIdle()
        assertEquals(listOf<String?>(key, key), recorder.keys)
        assertTrue("a success starts a new request", again.requestId != key)
    }

    @Test
    fun `IS-14 changing the form after a lost success never reuses the old key`() = runTest(dispatcher) {
        val state = SavedStateHandle()
        val vm = expenseVm(state)
        vm.onAmountChanged("1000")
        vm.onSharedChanged(true)
        val stored = vm.requestId
        // The process died right after this insert, before the new key was saved: the form comes back with the old key.
        AddExpense(expenses, settings, dispatcher)("10,00", true, null, stored)

        val back = expenseVm(state)
        assertEquals(stored, back.requestId)
        back.onAmountChanged("2000")
        assertTrue("new content, new key", back.requestId != stored)
        back.add()
        advanceUntilIdle()

        assertEquals(listOf(1000L, 2000L), ListExpenseLines(expenses, dispatcher)().map { it.amountCents })
    }

    @Test
    fun `DS-05 the description survives recreation, renews the key, reaches the store and clears after success`() = runTest(dispatcher) {
        val recorder = KeyRecorder(expenses)
        val state = SavedStateHandle()
        fun vm() = AddExpenseViewModel(
            state, AddExpense(recorder, settings, dispatcher), ListParticipants(people, dispatcher), GetCurrency(settings),
            ListExpenseLines(expenses, dispatcher), UndoExpense(expenses, dispatcher),
        )
        val first = vm()
        first.onAmountChanged("4500")
        first.onSharedChanged(true)
        first.onDescriptionChanged("Jantar")
        val again = vm()
        assertEquals("Jantar", again.description.value)

        val before = again.requestId
        again.onDescriptionChanged("Jantar do dia")
        assertTrue("new description, new key", again.requestId != before)
        again.add()
        advanceUntilIdle()

        assertEquals(listOf<String?>("Jantar do dia"), recorder.descriptions)
        assertEquals("", again.description.value)
    }

    @Test
    fun `DS-09 changing only the description after a lost success never reuses the old key`() = runTest(dispatcher) {
        val state = SavedStateHandle()
        val vm = expenseVm(state)
        vm.onAmountChanged("1000")
        vm.onSharedChanged(true)
        vm.onDescriptionChanged("Jantar")
        val stored = vm.requestId
        AddExpense(expenses, settings, dispatcher)("10,00", true, null, stored, "Jantar")

        val back = expenseVm(state)
        back.onDescriptionChanged("Bebida")
        assertTrue(back.requestId != stored)
        back.add()
        advanceUntilIdle()

        assertEquals(listOf("Jantar", "Bebida"), ListExpenseLines(expenses, dispatcher)().map { it.description })
    }

    @Test
    fun `SB-04 converted expenses keep their original amount and round one by one`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        RegisterPerson(people, dispatcher)("Ana")
        val usd = AddExpense(expenses, FakeSettings(Currency.USD), dispatcher)
        usd("3.50", true, null)
        usd("0.01", true, null)
        usd("0.01", true, null)
        AddExpense(expenses, settings, dispatcher)("10,00", true, null)
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { ExchangeRate(5_736_100, "x") }, MemoryRateCache()) { "2026-12-18" }

        val result = (CalculateSplit(people, expenses, settings, rates, dispatcher)() as Outcome.Success).value

        val parts = result.breakdown.getValue(result.shares.first().person.id).filterIsInstance<br.com.trevisansystems.billsplit.domain.ShareItem.SharedPart>()
        assertEquals(br.com.trevisansystems.billsplit.domain.OriginalAmount(350, Currency.USD), parts[0].original)
        assertEquals(2008L, parts[0].totalCents)
        assertEquals("each cent converts on its own", listOf(6L, 6L), parts.subList(1, 3).map { it.totalCents })
        assertEquals("no conversion, no original", null, parts[3].original)
        result.shares.forEach { share -> assertEquals(share.amountCents, result.breakdown.getValue(share.person.id).sumOf { it.amountCents }) }
    }

    @Test
    fun `SB-05 rows carry the breakdown and the open person survives recreation`() = runTest(dispatcher) {
        RegisterPerson(people, dispatcher)("Maria")
        val jose = (RegisterPerson(people, dispatcher)("José") as Outcome.Success).value
        AddExpense(expenses, settings, dispatcher)("45,00", true, null)
        AddExpense(expenses, settings, dispatcher)("10,00", false, jose.id)
        val rates = ExchangeRateRepositoryImpl(CountingRateSource { error("no rate needed") }, MemoryRateCache()) { "2026-12-18" }
        val state = SavedStateHandle()
        val vm = splitVm(CalculateSplit(people, expenses, settings, rates, dispatcher), state)
        observe(vm.state)
        vm.load()
        advanceUntilIdle()

        val row = (vm.state.value as SplitState.Ready).rows.single { it.personId == jose.id }
        assertEquals(2, row.items.size)
        vm.toggle(jose.id)
        assertEquals(jose.id, vm.expandedId.value)

        val maria = (vm.state.value as SplitState.Ready).rows.first().personId
        vm.toggle(maria)
        assertEquals("one open at a time", maria, vm.expandedId.value)
        vm.toggle(jose.id)
        val again = splitVm(CalculateSplit(people, expenses, settings, rates, dispatcher), state)
        assertEquals(jose.id, again.expandedId.value)
        again.toggle(jose.id)
        assertEquals(null, again.expandedId.value)
    }
}
