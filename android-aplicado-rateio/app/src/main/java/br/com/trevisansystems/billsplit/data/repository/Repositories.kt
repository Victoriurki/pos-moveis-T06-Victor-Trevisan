package br.com.trevisansystems.billsplit.data.repository

import android.content.SharedPreferences
import android.database.SQLException
import android.database.sqlite.SQLiteConstraintException
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.dao.SplitDao
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.SplitSummary
import br.com.trevisansystems.billsplit.domain.SplitHistoryRepository
import br.com.trevisansystems.billsplit.domain.ExpenseLine
import br.com.trevisansystems.billsplit.domain.AuditEntry
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Expense
import br.com.trevisansystems.billsplit.domain.ExpenseRepository
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.PersonRepository
import br.com.trevisansystems.billsplit.domain.SettingsRepository

class PersonRepositoryImpl(private val dao: PersonDao) : PersonRepository {

    override suspend fun registerForSplit(name: String): Outcome<Person> = try {
        Outcome.Success(dao.registerForSplit(name))
    } catch (e: SQLiteConstraintException) {
        Outcome.Failure(AppError.PERSON_ALREADY_REGISTERED)
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }

    override suspend fun suggestNames(query: String): List<String> = try {
        dao.suggest(query, MAX_SUGGESTIONS)
    } catch (e: SQLException) {
        emptyList()
    }

    override suspend fun participants(): List<Person> = try {
        dao.participants()
    } catch (e: SQLException) {
        emptyList()
    }

    override suspend fun delete(name: String): Outcome<Unit> = try {
        dao.delete(name)
        Outcome.Success(Unit)
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }

    override suspend fun registeredNames(): List<String> = try {
        dao.registeredNames()
    } catch (e: SQLException) {
        emptyList()
    }

    private companion object {
        const val MAX_SUGGESTIONS = 10
    }
}

class ExpenseRepositoryImpl(private val dao: ExpenseDao) : ExpenseRepository {

    override suspend fun add(amountCents: Long, currency: Currency, shared: Boolean, payerId: Long?, requestId: String?, description: String?): Outcome<Expense> = try {
        val id = dao.insert(amountCents, currency, shared, payerId, requestId, description)
        // A replayed key answers with what was stored, never with the data of the replay.
        Outcome.Success(dao.find(id) ?: Expense(id, amountCents, currency, shared, payerId, description))
    } catch (e: SQLiteConstraintException) {
        // Two writers with the same key at once: the UNIQUE index stopped the second, so read the first.
        requestId?.let { key -> dao.findByRequest(key) }?.let { Outcome.Success(it) } ?: Outcome.Failure(AppError.STORAGE_FAILURE)
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }

    override suspend fun all(): List<Expense> = try {
        dao.all()
    } catch (e: SQLException) {
        emptyList()
    }

    override suspend fun lines(): List<ExpenseLine> = try {
        dao.lines()
    } catch (e: SQLException) {
        emptyList()
    }

    override suspend fun undo(id: Long): Outcome<Unit> = try {
        dao.undo(id)
        Outcome.Success(Unit)
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }
}

class SplitHistoryRepositoryImpl(private val dao: SplitDao) : SplitHistoryRepository {

    override suspend fun summaries(): List<SplitSummary> = try {
        dao.summaries()
    } catch (e: SQLException) {
        emptyList()
    }

    override suspend fun audit(splitId: Long): List<AuditEntry> = try {
        dao.audit(splitId)
    } catch (e: SQLException) {
        emptyList()
    }

    override suspend fun startNew(): Outcome<Unit> = try {
        dao.startNew()
        Outcome.Success(Unit)
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }

    override suspend fun resume(splitId: Long): Outcome<Unit> = try {
        dao.resume(splitId)
        Outcome.Success(Unit)
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }
}

class PrefsSettingsRepository(private val prefs: SharedPreferences) : SettingsRepository {

    override fun currency(): Currency =
        prefs.getString(KEY_CURRENCY, null)?.let { stored -> Currency.entries.firstOrNull { it.name == stored } }
            ?: Currency.BRL

    override fun setCurrency(currency: Currency) {
        prefs.edit().putString(KEY_CURRENCY, currency.name).apply()
    }

    override fun markLanguageDefaulted(): Boolean {
        if (prefs.getBoolean(KEY_LANGUAGE_DEFAULTED, false)) return false
        prefs.edit().putBoolean(KEY_LANGUAGE_DEFAULTED, true).apply()
        return true
    }

    private companion object {
        const val KEY_CURRENCY = "currency"
        const val KEY_LANGUAGE_DEFAULTED = "languageDefaulted"
    }
}
