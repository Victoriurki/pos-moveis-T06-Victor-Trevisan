package br.com.trevisansystems.billsplit.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.RateSource
import br.com.trevisansystems.billsplit.domain.SettingsRepository
import br.com.trevisansystems.billsplit.data.rates.CachedRate
import br.com.trevisansystems.billsplit.data.rates.RateCache

/** Real SQLite database in memory (null name) for Robolectric tests. */
fun inMemoryDb(): BillSplitDbHelper = BillSplitDbHelper(ApplicationProvider.getApplicationContext(), null)

fun testPrefs(name: String) =
    ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(name, Context.MODE_PRIVATE)
        .also { it.edit().clear().commit() }

fun SQLiteDatabase.names(table: String): List<String> =
    rawQuery("SELECT name FROM $table ORDER BY _id", null).use { c ->
        buildList { while (c.moveToNext()) add(c.getString(0)) }
    }

fun SQLiteDatabase.count(table: String): Int =
    rawQuery("SELECT COUNT(*) FROM $table", null).use { c -> c.moveToFirst(); c.getInt(0) }

class FakeSettings(var value: Currency = Currency.BRL) : SettingsRepository {
    override fun currency(): Currency = value
    override fun setCurrency(currency: Currency) { value = currency }
    var languageDefaulted = false
    override fun markLanguageDefaulted(): Boolean = (!languageDefaulted).also { languageDefaulted = true }
}

class MemoryRateCache(var stored: CachedRate? = null) : RateCache {
    override fun read(): CachedRate? = stored
    override fun write(cached: CachedRate) { stored = cached }
}

class CountingRateSource(private val result: () -> ExchangeRate) : RateSource {
    var calls = 0
    override suspend fun fetch(): ExchangeRate { calls++; return result() }
}
