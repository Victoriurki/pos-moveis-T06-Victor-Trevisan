package br.com.trevisansystems.billsplit.di

import android.content.Context
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.dao.SplitDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.rates.AwesomeApiRateSource
import br.com.trevisansystems.billsplit.data.rates.ExchangeRateRepositoryImpl
import br.com.trevisansystems.billsplit.data.rates.PrefsRateCache
import br.com.trevisansystems.billsplit.data.repository.ExpenseRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.data.repository.PrefsSettingsRepository
import br.com.trevisansystems.billsplit.data.repository.SplitHistoryRepositoryImpl
import br.com.trevisansystems.billsplit.domain.SettingsRepository
import br.com.trevisansystems.billsplit.domain.usecase.AddExpense
import br.com.trevisansystems.billsplit.domain.usecase.UndoExpense
import br.com.trevisansystems.billsplit.domain.usecase.StartNewSplit
import br.com.trevisansystems.billsplit.domain.usecase.ResumeSplit
import br.com.trevisansystems.billsplit.domain.usecase.ListSplitHistory
import br.com.trevisansystems.billsplit.domain.usecase.ListExpenseLines
import br.com.trevisansystems.billsplit.domain.usecase.GetSplitAudit
import br.com.trevisansystems.billsplit.domain.usecase.CalculateSplit
import br.com.trevisansystems.billsplit.domain.usecase.DeletePerson
import br.com.trevisansystems.billsplit.domain.usecase.GetCurrency
import br.com.trevisansystems.billsplit.domain.usecase.ListParticipants
import br.com.trevisansystems.billsplit.domain.usecase.ListRegisteredNames
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.SetCurrency
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** Manual DI: the only place repositories and use cases are created (constitution). */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** Database and network run here. Tests swap it for a same-thread dispatcher. */
    var io: CoroutineDispatcher = Dispatchers.IO

    private val preferences = appContext.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)

    private val dbHelper by lazy { BillSplitDbHelper(appContext) }
    private val personRepository by lazy { PersonRepositoryImpl(PersonDao(dbHelper)) }
    private val expenseRepository by lazy { ExpenseRepositoryImpl(ExpenseDao(dbHelper)) }
    private val historyRepository by lazy { SplitHistoryRepositoryImpl(SplitDao(dbHelper)) }
    private val settingsRepository by lazy { PrefsSettingsRepository(preferences) }
    private val rateRepository by lazy {
        ExchangeRateRepositoryImpl(
            AwesomeApiRateSource(),
            PrefsRateCache(appContext.getSharedPreferences(PREFS_RATES, Context.MODE_PRIVATE)),
        ) { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    }

    fun registerPerson() = RegisterPerson(personRepository, io)
    fun suggestNames() = SuggestNames(personRepository, io)
    fun listParticipants() = ListParticipants(personRepository, io)
    fun listRegisteredNames() = ListRegisteredNames(personRepository, io)
    fun deletePerson() = DeletePerson(personRepository, io)
    fun addExpense() = AddExpense(expenseRepository, settingsRepository, io)
    fun calculateSplit() = CalculateSplit(personRepository, expenseRepository, settingsRepository, rateRepository, io)
    fun settings(): SettingsRepository = settingsRepository
    fun listExpenseLines() = ListExpenseLines(expenseRepository, io)
    fun undoExpense() = UndoExpense(expenseRepository, io)
    fun listSplitHistory() = ListSplitHistory(historyRepository, io)
    fun getSplitAudit() = GetSplitAudit(historyRepository, io)
    fun startNewSplit() = StartNewSplit(historyRepository, io)
    fun resumeSplit() = ResumeSplit(historyRepository, io)
    fun getCurrency() = GetCurrency(settingsRepository)
    fun setCurrency() = SetCurrency(settingsRepository)

    private companion object {
        const val PREFS_SETTINGS = "settings"
        const val PREFS_RATES = "exchange_rate"
    }
}
