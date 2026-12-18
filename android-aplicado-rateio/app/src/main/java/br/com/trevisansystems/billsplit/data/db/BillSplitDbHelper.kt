package br.com.trevisansystems.billsplit.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import br.com.trevisansystems.billsplit.domain.PersonName

/** SQLite schema of the app. A null [dbName] creates an in-memory database (used by tests). */
class BillSplitDbHelper(context: Context, dbName: String? = DB_NAME) :
    SQLiteOpenHelper(context, dbName, null, DB_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    /** One path for every database: a fresh one is built as v1 and upgraded like an installed one. */
    override fun onCreate(db: SQLiteDatabase) {
        createVersion1(db)
        upgradeToVersion2(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) upgradeToVersion2(db)
    }

    private fun createVersion1(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_ALL_PEOPLE (
              _id INTEGER PRIMARY KEY AUTOINCREMENT,
              name TEXT NOT NULL UNIQUE COLLATE NOCASE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_PEOPLE_TO_SPLIT (
              _id INTEGER PRIMARY KEY AUTOINCREMENT,
              name TEXT NOT NULL UNIQUE COLLATE NOCASE
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE $TABLE_EXPENSES (
              _id INTEGER PRIMARY KEY AUTOINCREMENT,
              amountCents INTEGER NOT NULL CHECK (amountCents > 0),
              currency TEXT NOT NULL CHECK (currency IN ('BRL','USD')),
              shared INTEGER NOT NULL CHECK (shared IN (0,1)),
              payerId INTEGER REFERENCES $TABLE_PEOPLE_TO_SPLIT(_id),
              CHECK ((shared = 1 AND payerId IS NULL) OR (shared = 0 AND payerId IS NOT NULL))
            )
            """.trimIndent(),
        )
    }

    /**
     * v2: people are compared by [PersonName.key] (no accents, cedilla, case or extra spaces).
     * Spellings that collapse to the same key are merged: the first registered row is kept and
     * individual expenses of the duplicates are moved to it before they are deleted. Runs inside
     * the helper's transaction, so a failure leaves the database at v1.
     */
    private fun upgradeToVersion2(db: SQLiteDatabase) {
        for (table in listOf(TABLE_ALL_PEOPLE, TABLE_PEOPLE_TO_SPLIT)) {
            db.execSQL("ALTER TABLE $table ADD COLUMN nameKey TEXT NOT NULL DEFAULT ''")
            db.rawQuery("SELECT _id, name FROM $table", null).use { c ->
                while (c.moveToNext()) {
                    db.execSQL("UPDATE $table SET nameKey = ? WHERE _id = ?", arrayOf(PersonName.key(c.getString(1)), c.getLong(0)))
                }
            }
        }
        db.execSQL(
            "DELETE FROM $TABLE_ALL_PEOPLE WHERE _id NOT IN (SELECT MIN(_id) FROM $TABLE_ALL_PEOPLE GROUP BY nameKey)",
        )
        db.execSQL(
            """
            UPDATE $TABLE_EXPENSES SET payerId = (
              SELECT MIN(kept._id) FROM $TABLE_PEOPLE_TO_SPLIT kept
              WHERE kept.nameKey = (SELECT dup.nameKey FROM $TABLE_PEOPLE_TO_SPLIT dup WHERE dup._id = $TABLE_EXPENSES.payerId)
            )
            WHERE payerId IS NOT NULL
            """.trimIndent(),
        )
        db.execSQL(
            "DELETE FROM $TABLE_PEOPLE_TO_SPLIT WHERE _id NOT IN (SELECT MIN(_id) FROM $TABLE_PEOPLE_TO_SPLIT GROUP BY nameKey)",
        )
        db.execSQL("CREATE UNIQUE INDEX idx_allPeople_nameKey ON $TABLE_ALL_PEOPLE(nameKey)")
        db.execSQL("CREATE UNIQUE INDEX idx_peopleToSplit_nameKey ON $TABLE_PEOPLE_TO_SPLIT(nameKey)")
    }

    companion object {
        const val DB_NAME = "billsplit.db"
        const val DB_VERSION = 2
        const val TABLE_ALL_PEOPLE = "allPeople"
        const val TABLE_PEOPLE_TO_SPLIT = "peopleToSplit"
        const val TABLE_EXPENSES = "expenses"
    }
}
