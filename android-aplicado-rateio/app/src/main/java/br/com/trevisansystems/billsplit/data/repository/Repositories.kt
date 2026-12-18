package br.com.trevisansystems.billsplit.data.repository

import android.content.SharedPreferences
import android.database.SQLException
import android.database.sqlite.SQLiteConstraintException
import br.com.trevisansystems.billsplit.data.dao.ExpenseDao
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.domain.AppError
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

    override suspend fun add(amountCents: Long, currency: Currency, shared: Boolean, payerId: Long?): Outcome<Expense> = try {
        val id = dao.insert(amountCents, currency, shared, payerId)
        Outcome.Success(Expense(id, amountCents, currency, shared, payerId))
    } catch (e: SQLException) {
        Outcome.Failure(AppError.STORAGE_FAILURE)
    }

    override suspend fun all(): List<Expense> = try {
        dao.all()
    } catch (e: SQLException) {
        emptyList()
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
