package br.com.trevisansystems.billsplit.data

import br.com.trevisansystems.billsplit.data.rates.AwesomeApiRateSource
import br.com.trevisansystems.billsplit.data.rates.CachedRate
import br.com.trevisansystems.billsplit.data.rates.ExchangeRateRepositoryImpl
import br.com.trevisansystems.billsplit.data.rates.PrefsRateCache
import br.com.trevisansystems.billsplit.data.repository.PrefsSettingsRepository
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.GetCurrency
import br.com.trevisansystems.billsplit.domain.usecase.SetCurrency
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** CA-17, CA-18, CA-19, CA-20, CA-21, CA-41 */
@RunWith(RobolectricTestRunner::class)
class SettingsAndRatesTest {

    private val today = ExchangeRate(5_720_900, "2026-12-17 09:25:17")
    private val yesterday = ExchangeRate(5_700_000, "2026-12-16 17:00:00")

    @Test
    fun `CA-17 currency defaults to BRL and persists across instances`() {
        val prefs = testPrefs("settings-test")
        assertEquals(Currency.BRL, GetCurrency(PrefsSettingsRepository(prefs))())

        SetCurrency(PrefsSettingsRepository(prefs))(Currency.USD)

        assertEquals(Currency.USD, GetCurrency(PrefsSettingsRepository(prefs))())
    }

    @Test
    fun `CA-44 language default is applied only once and persists`() {
        val prefs = testPrefs("settings-lang")
        val first = PrefsSettingsRepository(prefs)

        assertEquals(true, first.markLanguageDefaulted())
        assertEquals(false, first.markLanguageDefaulted())
        assertEquals(false, PrefsSettingsRepository(reopenPrefs("settings-lang")).markLanguageDefaulted())
    }

    @Test
    fun `CA-18 fetches once per day, caches with the fetch date and refreshes a stale cache`() = runTest {
        val source = CountingRateSource { today }
        val cache = PrefsRateCache(testPrefs("rates-test"))
        val repo = ExchangeRateRepositoryImpl(source, cache) { "2026-12-17" }

        assertEquals(Outcome.Success(today), repo.todayRate())
        assertEquals(Outcome.Success(today), repo.todayRate())
        assertEquals(1, source.calls)
        assertEquals(CachedRate(today, "2026-12-17"), PrefsRateCache(reopenPrefs("rates-test")).read())

        val stale = MemoryRateCache(CachedRate(yesterday, "2026-12-16"))
        val fresh = CountingRateSource { today }
        assertEquals(Outcome.Success(today), ExchangeRateRepositoryImpl(fresh, stale) { "2026-12-17" }.todayRate())
        assertEquals(1, fresh.calls)
        assertEquals(CachedRate(today, "2026-12-17"), stale.stored)
    }

    @Test
    fun `CA-19 offline falls back to the rate fetched on another day`() = runTest {
        val source = CountingRateSource { throw IOException("offline") }
        val repo = ExchangeRateRepositoryImpl(source, MemoryRateCache(CachedRate(yesterday, "2026-12-16"))) { "2026-12-17" }

        assertEquals(Outcome.Success(yesterday), repo.todayRate())
        assertEquals(1, source.calls)
    }

    @Test
    fun `CA-41 weekend quote dated friday is cached by fetch date`() = runTest {
        val friday = ExchangeRate(5_700_000, "2026-12-11 17:59:59")
        val source = CountingRateSource { friday }
        val repo = ExchangeRateRepositoryImpl(source, MemoryRateCache()) { "2026-12-12" }

        assertEquals(Outcome.Success(friday), repo.todayRate())
        assertEquals(Outcome.Success(friday), repo.todayRate())
        assertEquals(1, source.calls)
    }

    @Test
    fun `CA-20 without cache any source failure is RATE_UNAVAILABLE`() = runTest {
        val offline = ExchangeRateRepositoryImpl(CountingRateSource { throw IOException("offline") }, MemoryRateCache()) { "2026-12-17" }
        val broken = ExchangeRateRepositoryImpl(CountingRateSource { throw JSONException("changed payload") }, MemoryRateCache()) { "2026-12-17" }

        assertEquals(Outcome.Failure(AppError.RATE_UNAVAILABLE), offline.todayRate())
        assertEquals(Outcome.Failure(AppError.RATE_UNAVAILABLE), broken.todayRate())
    }

    @Test
    fun `CA-21 parses the AwesomeAPI payload and rejects one without bid`() {
        val json = """{"USDBRL":{"code":"USD","codein":"BRL","bid":"5.7209","ask":"5.7214","create_date":"2026-12-17 09:25:17"}}"""

        assertEquals(today, AwesomeApiRateSource.parse(json))
        try {
            AwesomeApiRateSource.parse("""{"USDBRL":{"create_date":"2026-12-17 09:25:17"}}""")
            throw AssertionError("expected JSONException")
        } catch (expected: JSONException) {
            // missing bid
        }
    }
}

/** Same SharedPreferences file without clearing it (reopen check for CA-18). */
private fun reopenPrefs(name: String) =
    androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        .getSharedPreferences(name, android.content.Context.MODE_PRIVATE)
