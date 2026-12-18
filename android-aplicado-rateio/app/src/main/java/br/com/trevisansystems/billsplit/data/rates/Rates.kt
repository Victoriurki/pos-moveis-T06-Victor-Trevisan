package br.com.trevisansystems.billsplit.data.rates

import android.content.SharedPreferences
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.ExchangeRate
import br.com.trevisansystems.billsplit.domain.ExchangeRateRepository
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.RateSource
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.cancellation.CancellationException
import org.json.JSONException
import org.json.JSONObject

/** A quote plus the device date it was fetched on (not the API's quote date, which stalls on weekends). */
data class CachedRate(val rate: ExchangeRate, val fetchedOn: String)

interface RateCache {
    fun read(): CachedRate?
    fun write(cached: CachedRate)
}

class PrefsRateCache(private val prefs: SharedPreferences) : RateCache {

    override fun read(): CachedRate? {
        if (!prefs.contains(KEY_MICROS)) return null
        val quotedAt = prefs.getString(KEY_QUOTED_AT, null) ?: return null
        val fetchedOn = prefs.getString(KEY_FETCHED_ON, null) ?: return null
        return CachedRate(ExchangeRate(prefs.getLong(KEY_MICROS, 0), quotedAt), fetchedOn)
    }

    override fun write(cached: CachedRate) {
        prefs.edit()
            .putLong(KEY_MICROS, cached.rate.brlPerUsdMicros)
            .putString(KEY_QUOTED_AT, cached.rate.quotedAt)
            .putString(KEY_FETCHED_ON, cached.fetchedOn)
            .apply()
    }

    private companion object {
        const val KEY_MICROS = "brlPerUsdMicros"
        const val KEY_QUOTED_AT = "quotedAt"
        const val KEY_FETCHED_ON = "fetchedOn"
    }
}

/** USD-BRL quote from AwesomeAPI. Sends no user data; blocking I/O, so callers run it off the main thread. */
class AwesomeApiRateSource(private val url: String = URL_USD_BRL) : RateSource {

    override suspend fun fetch(): ExchangeRate {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("HTTP ${connection.responseCode}")
            }
            return parse(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val URL_USD_BRL = "https://economia.awesomeapi.com.br/json/last/USD-BRL"
        private const val TIMEOUT_MS = 10_000

        /** Throws [JSONException] when `USDBRL.bid` is missing or not a positive number. */
        fun parse(json: String): ExchangeRate {
            val quote = JSONObject(json).getJSONObject("USDBRL")
            val bid = try {
                BigDecimal(quote.getString("bid"))
            } catch (e: NumberFormatException) {
                throw JSONException("bid is not a number")
            }
            val micros = bid.movePointRight(6).setScale(0, RoundingMode.HALF_UP).toLong()
            if (micros <= 0) throw JSONException("bid must be positive")
            return ExchangeRate(micros, quote.optString("create_date", ""))
        }
    }
}

/** Fetches at most once per device day; any source failure falls back to the cached quote. */
class ExchangeRateRepositoryImpl(
    private val source: RateSource,
    private val cache: RateCache,
    private val today: () -> String,
) : ExchangeRateRepository {

    override suspend fun todayRate(): Outcome<ExchangeRate> {
        val cached = cache.read()
        val day = today()
        if (cached != null && cached.fetchedOn == day) return Outcome.Success(cached.rate)
        return try {
            val fresh = source.fetch()
            cache.write(CachedRate(fresh, day))
            Outcome.Success(fresh)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached?.let { Outcome.Success(it.rate) } ?: Outcome.Failure(AppError.RATE_UNAVAILABLE)
        }
    }
}
