package br.com.trevisansystems.billsplit.data.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_ALL_PEOPLE
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_EXPENSES
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper.Companion.TABLE_PEOPLE_TO_SPLIT
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Expense
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.domain.PersonName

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
            db.execSQL(
                "UPDATE $TABLE_EXPENSES SET shared = 1, payerId = NULL " +
                    "WHERE payerId IN (SELECT _id FROM $TABLE_PEOPLE_TO_SPLIT WHERE nameKey = ?)",
                arrayOf(key),
            )
            db.delete(TABLE_PEOPLE_TO_SPLIT, "nameKey = ?", arrayOf(key))
            db.delete(TABLE_ALL_PEOPLE, "nameKey = ?", arrayOf(key))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun registeredNames(): List<String> =
        helper.readableDatabase.rawQuery("SELECT name FROM $TABLE_ALL_PEOPLE ORDER BY nameKey", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }

    fun participants(): List<Person> =
        helper.readableDatabase.rawQuery("SELECT _id, name FROM $TABLE_PEOPLE_TO_SPLIT ORDER BY _id", null).use { c ->
            buildList { while (c.moveToNext()) add(Person(c.getLong(0), c.getString(1))) }
        }
}

class ExpenseDao(private val helper: BillSplitDbHelper) {

    fun insert(amountCents: Long, currency: Currency, shared: Boolean, payerId: Long?): Long {
        val values = ContentValues().apply {
            put("amountCents", amountCents)
            put("currency", currency.name)
            put("shared", if (shared) 1 else 0)
            if (payerId == null) putNull("payerId") else put("payerId", payerId)
        }
        return helper.writableDatabase.insertOrThrow(TABLE_EXPENSES, null, values)
    }

    fun all(): List<Expense> =
        helper.readableDatabase.rawQuery(
            "SELECT _id, amountCents, currency, shared, payerId FROM $TABLE_EXPENSES ORDER BY _id", null,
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
                        ),
                    )
                }
            }
        }
}
