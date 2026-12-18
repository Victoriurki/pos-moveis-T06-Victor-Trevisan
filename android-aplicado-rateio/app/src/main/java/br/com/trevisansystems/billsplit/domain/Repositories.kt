package br.com.trevisansystems.billsplit.domain

interface PersonRepository {
    suspend fun registerForSplit(name: String): Outcome<Person>
    suspend fun suggestNames(query: String): List<String>
    suspend fun participants(): List<Person>
    suspend fun registeredNames(): List<String>
    suspend fun delete(name: String): Outcome<Unit>
}

interface ExpenseRepository {
    suspend fun add(amountCents: Long, currency: Currency, shared: Boolean, payerId: Long?, requestId: String? = null, description: String? = null): Outcome<Expense>
    suspend fun all(): List<Expense>
    suspend fun lines(): List<ExpenseLine>
    suspend fun undo(id: Long): Outcome<Unit>
}

interface SettingsRepository {
    fun currency(): Currency
    fun setCurrency(currency: Currency)

    /** True only the first time: the app then applies its default language (pt-BR) once. */
    fun markLanguageDefaulted(): Boolean
}

interface ExchangeRateRepository {
    suspend fun todayRate(): Outcome<ExchangeRate>
}

/** Remote quote source. Throws on network or payload failure; the repository turns that into an [Outcome]. */
fun interface RateSource {
    suspend fun fetch(): ExchangeRate
}
