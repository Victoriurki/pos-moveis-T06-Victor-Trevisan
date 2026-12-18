package br.com.trevisansystems.billsplit.domain

enum class Currency { BRL, USD }

data class Person(val id: Long, val name: String)

data class Expense(
    val id: Long,
    val amountCents: Long,
    val currency: Currency,
    val shared: Boolean,
    val payerId: Long?,
    val description: String? = null,
)

data class Share(val person: Person, val amountCents: Long)

/** USD-BRL quote in micro-units (5.7209 BRL per USD -> 5_720_900) to keep money out of floating point. */
data class ExchangeRate(val brlPerUsdMicros: Long, val quotedAt: String)

data class SplitResult(
    val currency: Currency,
    val shares: List<Share>,
    val rateUsed: ExchangeRate?,
    /** What makes up each share, by person id (SDD share-breakdown). */
    val breakdown: Map<Long, List<ShareItem>> = emptyMap(),
)

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val error: AppError) : Outcome<Nothing>
}

enum class AppError {
    EMPTY_NAME,
    PERSON_ALREADY_REGISTERED,
    INVALID_AMOUNT,
    DESCRIPTION_TOO_LONG,
    PAYER_REQUIRED,
    RATE_UNAVAILABLE,
    STORAGE_FAILURE,
}
