package br.com.trevisansystems.billsplit.data.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.NOW
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_ALL_PEOPLE
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_AUDIT
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_SPLITS
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_SPLIT_EXPENSES
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_SPLIT_PEOPLE
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_EXPENSES
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_PEOPLE_TO_SPLIT
import br.com.trevisansystems.billsplit.domain.AuditAction
import br.com.trevisansystems.billsplit.domain.AuditEntry
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Expense
import br.com.trevisansystems.billsplit.domain.ExpenseLine
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.PersonName
import br.com.trevisansystems.billsplit.domain.SplitSummary

/**
 * Writes one audit line, always inside the caller's transaction (SDD split-history): if the action
 * fails the line is rolled back, and if the line fails the action is. [splitId] null = the active split.
 */
private fun SQLiteDatabase.audit(
    action: AuditAction,
    personName: String? = null,
    amountCents: Long? = null,
    currency: Currency? = null,
    shared: Boolean? = null,
    splitId: Long? = null,
    description: String? = null,
) {
    execSQL(
        "INSERT INTO $TABLE_AUDIT (splitId, at, action, personName, amountCents, currency, shared, description) " +
            "VALUES (COALESCE(?, (SELECT _id FROM $TABLE_SPLITS WHERE active = 1)), $NOW, ?, ?, ?, ?, ?, ?)",
        arrayOf(splitId, action.name, personName, amountCents, currency?.name, shared?.let { if (it) 1 else 0 }, description),
    )
}

private inline fun <T> SQLiteDatabase.inTransaction(block: SQLiteDatabase.() -> T): T {
    beginTransaction()
    try {
        return block().also { setTransactionSuccessful() }
    } finally {
        endTransaction()
    }
}

class PersonDao(private val helper: BillSplitDbHelper) {

    /**
     * Remembers the name in allPeople (ignored if already known) and adds it to peopleToSplit, in one
     * transaction. Throws SQLiteConstraintException when the name is already in the split.
     */
    fun registerForSplit(name: String): Person {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("name", name)
                put("nameKey", PersonName.key(name))
            }
            db.insertWithOnConflict(TABLE_ALL_PEOPLE, null, values, SQLiteDatabase.CONFLICT_IGNORE)
            val id = db.insertOrThrow(TABLE_PEOPLE_TO_SPLIT, null, values)
            db.audit(AuditAction.PERSON_ADDED, personName = name)
            db.setTransactionSuccessful()
            return Person(id, name)
        } finally {
            db.endTransaction()
        }
    }

    /** Matches by [PersonName.key], so "jose" finds "José" and "çal" finds "Gonçalves". */
    fun suggest(query: String, limit: Int): List<String> {
        val key = PersonName.key(query)
        val pattern = "%" + key.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        return helper.readableDatabase.rawQuery(
            "SELECT name FROM $TABLE_ALL_PEOPLE WHERE nameKey LIKE ? ESCAPE '\\' ORDER BY nameKey LIMIT ?",
            arrayOf(pattern, limit.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
    }

    /**
     * Removes the person (by [PersonName.key]) from the split and from the history in one transaction.
     * Expenses only they paid become shared, so the table total does not change. Absent name: no-op.
     */
    fun delete(name: String) {
        val key = PersonName.key(name)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val stored = db.rawQuery("SELECT name FROM $TABLE_PEOPLE_TO_SPLIT WHERE nameKey = ?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
            db.execSQL(
                "UPDATE $TABLE_EXPENSES SET shared = 1, payerId = NULL " +
                    "WHERE payerId IN (SELECT _id FROM $TABLE_PEOPLE_TO_SPLIT WHERE nameKey = ?)",
                arrayOf(key),
            )
            db.delete(TABLE_PEOPLE_TO_SPLIT, "nameKey = ?", arrayOf(key))
            db.delete(TABLE_ALL_PEOPLE, "nameKey = ?", arrayOf(key))
            if (stored != null) db.audit(AuditAction.PERSON_REMOVED, personName = stored)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** People of the active split (SDD split-history), ordered by the normalized key. */
    fun registeredNames(): List<String> =
        helper.readableDatabase.rawQuery("SELECT name FROM $TABLE_PEOPLE_TO_SPLIT ORDER BY nameKey", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }

    fun participants(): List<Person> =
        helper.readableDatabase.rawQuery("SELECT _id, name FROM $TABLE_PEOPLE_TO_SPLIT ORDER BY _id", null).use { c ->
            buildList { while (c.moveToNext()) add(Person(c.getLong(0), c.getString(1))) }
        }
}

class ExpenseDao(private val helper: BillSplitDbHelper) {

    /**
     * Stores the expense and its audit line in one transaction. With a [requestId] already stored, returns
     * that expense's id and writes nothing: the same submission never counts twice (SDD input-safety).
     */
    fun insert(
        amountCents: Long,
        currency: Currency,
        shared: Boolean,
        payerId: Long?,
        requestId: String? = null,
        description: String? = null,
    ): Long {
        val values = ContentValues().apply {
            put("amountCents", amountCents)
            put("currency", currency.name)
            put("shared", if (shared) 1 else 0)
            if (payerId == null) putNull("payerId") else put("payerId", payerId)
            if (requestId == null) putNull("requestId") else put("requestId", requestId)
            if (description == null) putNull("description") else put("description", description)
        }
        return helper.writableDatabase.inTransaction {
            val existing = requestId?.let { key ->
                rawQuery("SELECT _id FROM $TABLE_EXPENSES WHERE requestId = ?", arrayOf(key)).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            }
            existing ?: insertOrThrow(TABLE_EXPENSES, null, values).also {
                audit(AuditAction.EXPENSE_ADDED, payerName(payerId), amountCents, currency, shared, description = description)
            }
        }
    }

    fun find(id: Long): Expense? = all().firstOrNull { it.id == id }

    fun findByRequest(requestId: String): Expense? =
        helper.readableDatabase.rawQuery("SELECT _id FROM $TABLE_EXPENSES WHERE requestId = ?", arrayOf(requestId)).use { c ->
            if (c.moveToFirst()) find(c.getLong(0)) else null
        }

    /** Expenses of the active split with the payer's name, in the order they were added. */
    fun lines(): List<ExpenseLine> =
        helper.readableDatabase.rawQuery(
            "SELECT e._id, e.amountCents, e.currency, e.shared, p.name, e.description FROM $TABLE_EXPENSES e " +
                "LEFT JOIN $TABLE_PEOPLE_TO_SPLIT p ON p._id = e.payerId ORDER BY e._id",
            null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(ExpenseLine(c.getLong(0), c.getLong(1), Currency.valueOf(c.getString(2)), c.getInt(3) == 1, c.getStringOrNull(4), c.getStringOrNull(5)))
                }
            }
        }

    /** Logs and removes the expense in one transaction; an unknown id is a no-op. */
    fun undo(id: Long) {
        helper.writableDatabase.inTransaction {
            val line = rawQuery(
                "SELECT e._id, e.amountCents, e.currency, e.shared, p.name, e.description FROM $TABLE_EXPENSES e " +
                    "LEFT JOIN $TABLE_PEOPLE_TO_SPLIT p ON p._id = e.payerId WHERE e._id = ?",
                arrayOf(id.toString()),
            ).use { c ->
                if (c.moveToFirst()) ExpenseLine(c.getLong(0), c.getLong(1), Currency.valueOf(c.getString(2)), c.getInt(3) == 1, c.getStringOrNull(4), c.getStringOrNull(5)) else null
            } ?: return@inTransaction
            audit(AuditAction.EXPENSE_UNDONE, line.payerName, line.amountCents, line.currency, line.shared, description = line.description)
            delete(TABLE_EXPENSES, "_id = ?", arrayOf(id.toString()))
        }
    }

    private fun SQLiteDatabase.payerName(payerId: Long?): String? = payerId?.let {
        rawQuery("SELECT name FROM $TABLE_PEOPLE_TO_SPLIT WHERE _id = ?", arrayOf(it.toString())).use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    fun all(): List<Expense> =
        helper.readableDatabase.rawQuery(
            "SELECT _id, amountCents, currency, shared, payerId, description FROM $TABLE_EXPENSES ORDER BY _id", null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        Expense(
                            id = c.getLong(0),
                            amountCents = c.getLong(1),
                            currency = Currency.valueOf(c.getString(2)),
                            shared = c.getInt(3) == 1,
                            payerId = if (c.isNull(4)) null else c.getLong(4),
                            description = c.getStringOrNull(5),
                        ),
                    )
                }
            }
        }
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)

/**
 * Splits, their snapshots and the audit log (SDD split-history). peopleToSplit and expenses always
 * hold the active split; archiving copies them into splitPeople/splitExpenses (payer by nameKey).
 */
class SplitDao(private val helper: BillSplitDbHelper) {

    /** Splits with people or expenses, newest first; an empty active split is not listed. */
    fun summaries(): List<SplitSummary> {
        val db = helper.readableDatabase
        val splits = db.rawQuery("SELECT _id, startedAt, active FROM $TABLE_SPLITS ORDER BY _id", null).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getLong(0), c.getString(1), c.getInt(2) == 1)) }
        }
        return splits.map { (id, startedAt, active) ->
            val people = if (active) {
                db.scalar("SELECT COUNT(*) FROM $TABLE_PEOPLE_TO_SPLIT")
            } else {
                db.scalar("SELECT COUNT(*) FROM $TABLE_SPLIT_PEOPLE WHERE splitId = ?", id)
            }
            val totals = if (active) {
                db.totals("SELECT currency, SUM(amountCents) FROM $TABLE_EXPENSES GROUP BY currency")
            } else {
                db.totals("SELECT currency, SUM(amountCents) FROM $TABLE_SPLIT_EXPENSES WHERE splitId = ? GROUP BY currency", id)
            }
            SplitSummary(id, 0, startedAt, active, people.toInt(), totals)
        }
            .filter { it.people > 0 || it.totals.isNotEmpty() }
            .mapIndexed { index, split -> split.copy(number = index + 1) }
            .reversed()
    }

    fun audit(splitId: Long): List<AuditEntry> =
        helper.readableDatabase.rawQuery(
            "SELECT at, action, personName, amountCents, currency, shared, description FROM $TABLE_AUDIT WHERE splitId = ? ORDER BY _id",
            arrayOf(splitId.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        AuditEntry(
                            at = c.getString(0),
                            action = AuditAction.valueOf(c.getString(1)),
                            personName = c.getStringOrNull(2),
                            amountCents = if (c.isNull(3)) null else c.getLong(3),
                            currency = c.getStringOrNull(4)?.let { Currency.valueOf(it) },
                            shared = if (c.isNull(5)) null else c.getInt(5) == 1,
                            description = c.getStringOrNull(6),
                        ),
                    )
                }
            }
        }

    /** Archives the active split and opens an empty one; allPeople (suggestions) is untouched. */
    fun startNew() {
        helper.writableDatabase.inTransaction {
            if (activeIsEmpty()) return@inTransaction
            archiveActive()
            execSQL("INSERT INTO $TABLE_SPLITS (startedAt, active) VALUES ($NOW, 1)")
            audit(AuditAction.SPLIT_STARTED)
        }
    }

    /** Archives the active split and restores [splitId]; the active or an unknown id is a no-op. */
    fun resume(splitId: Long) {
        helper.writableDatabase.inTransaction {
            val exists = scalar("SELECT COUNT(*) FROM $TABLE_SPLITS WHERE _id = ? AND active = 0", splitId) > 0
            if (!exists) return@inTransaction
            archiveActive()
            val id = splitId.toString()
            execSQL(
                "INSERT INTO $TABLE_PEOPLE_TO_SPLIT (name, nameKey) " +
                    "SELECT name, nameKey FROM $TABLE_SPLIT_PEOPLE WHERE splitId = ? ORDER BY position",
                arrayOf(id),
            )
            execSQL(
                "INSERT OR IGNORE INTO $TABLE_ALL_PEOPLE (name, nameKey) SELECT name, nameKey FROM $TABLE_SPLIT_PEOPLE WHERE splitId = ?",
                arrayOf(id),
            )
            execSQL(
                "INSERT INTO $TABLE_EXPENSES (amountCents, currency, shared, payerId, description) " +
                    "SELECT s.amountCents, s.currency, s.shared, p._id, s.description FROM $TABLE_SPLIT_EXPENSES s " +
                    "LEFT JOIN $TABLE_PEOPLE_TO_SPLIT p ON p.nameKey = s.payerKey WHERE s.splitId = ? ORDER BY s._id",
                arrayOf(id),
            )
            delete(TABLE_SPLIT_EXPENSES, "splitId = ?", arrayOf(id))
            delete(TABLE_SPLIT_PEOPLE, "splitId = ?", arrayOf(id))
            execSQL("UPDATE $TABLE_SPLITS SET active = 1 WHERE _id = ?", arrayOf(splitId))
            audit(AuditAction.SPLIT_RESUMED)
        }
    }

    private fun SQLiteDatabase.activeIsEmpty(): Boolean =
        scalar("SELECT COUNT(*) FROM $TABLE_PEOPLE_TO_SPLIT") == 0L && scalar("SELECT COUNT(*) FROM $TABLE_EXPENSES") == 0L

    /**
     * Snapshot of the active split (replacing an older one), logged, deactivated and emptied. An empty
     * split is never kept in the history: it is discarded together with its log.
     */
    private fun SQLiteDatabase.archiveActive() {
        val active = scalar("SELECT _id FROM $TABLE_SPLITS WHERE active = 1")
        val id = active.toString()
        if (activeIsEmpty()) {
            delete(TABLE_AUDIT, "splitId = ?", arrayOf(id))
            delete(TABLE_SPLIT_EXPENSES, "splitId = ?", arrayOf(id))
            delete(TABLE_SPLIT_PEOPLE, "splitId = ?", arrayOf(id))
            delete(TABLE_SPLITS, "_id = ?", arrayOf(id))
            return
        }
        delete(TABLE_SPLIT_EXPENSES, "splitId = ?", arrayOf(id))
        delete(TABLE_SPLIT_PEOPLE, "splitId = ?", arrayOf(id))
        execSQL(
            "INSERT INTO $TABLE_SPLIT_PEOPLE (splitId, position, name, nameKey) SELECT ?, _id, name, nameKey FROM $TABLE_PEOPLE_TO_SPLIT",
            arrayOf(active),
        )
        execSQL(
            "INSERT INTO $TABLE_SPLIT_EXPENSES (splitId, amountCents, currency, shared, payerKey, description) " +
                "SELECT ?, e.amountCents, e.currency, e.shared, p.nameKey, e.description FROM $TABLE_EXPENSES e " +
                "LEFT JOIN $TABLE_PEOPLE_TO_SPLIT p ON p._id = e.payerId ORDER BY e._id",
            arrayOf(active),
        )
        audit(AuditAction.SPLIT_ARCHIVED, splitId = active)
        execSQL("UPDATE $TABLE_SPLITS SET active = 0 WHERE _id = ?", arrayOf(active))
        delete(TABLE_EXPENSES, null, null)
        delete(TABLE_PEOPLE_TO_SPLIT, null, null)
    }

    private fun SQLiteDatabase.scalar(sql: String, vararg args: Long): Long =
        rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    private fun SQLiteDatabase.totals(sql: String, vararg args: Long): Map<Currency, Long> =
        rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            buildMap { while (c.moveToNext()) put(Currency.valueOf(c.getString(0)), c.getLong(1)) }
        }
}
