package br.com.trevisansystems.billsplit.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** accent-insensitive-names CA-03..CA-09 */
@RunWith(RobolectricTestRunner::class)
class AccentInsensitiveNamesTest {

    private fun keys(db: SQLiteDatabase, table: String): List<String> =
        db.rawQuery("SELECT nameKey FROM $table ORDER BY _id", null).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    /** Tables and indexes as SQLite stores them, for comparing a migrated database with a fresh one. */
    private fun schemaOf(db: SQLiteDatabase): List<String> =
        db.rawQuery(
            "SELECT type || ' ' || name || ' ' || IFNULL(sql, '') FROM sqlite_master " +
                "WHERE type IN ('table','index') AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata' ORDER BY name",
            null,
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0).replace(Regex("\\s+"), "")) } }

    @Test
    fun `AN CA-03 spellings differing only in accent, case or spaces are the same person`() = runTest {
        val helper = inMemoryDb()
        val register = RegisterPerson(PersonRepositoryImpl(PersonDao(helper)), StandardTestDispatcher(testScheduler))
        assertEquals("José Pereira", (register("José Pereira") as Outcome.Success).value.name)

        listOf("Jose Pereira", "JOSÉ PEREIRA", "  josé   pereira ").forEach {
            assertEquals("'$it'", Outcome.Failure(AppError.PERSON_ALREADY_REGISTERED), register(it))
        }
        assertEquals(listOf("José Pereira"), helper.readableDatabase.names("allPeople"))
        assertEquals(listOf("José Pereira"), helper.readableDatabase.names("peopleToSplit"))
        helper.close()
    }

    @Test
    fun `AN CA-04 stored name has collapsed spaces and a normalized key`() = runTest {
        val helper = inMemoryDb()
        val register = RegisterPerson(PersonRepositoryImpl(PersonDao(helper)), StandardTestDispatcher(testScheduler))

        assertEquals("Maria da Silva", (register("  Maria   da  Silva ") as Outcome.Success).value.name)

        val db = helper.readableDatabase
        assertEquals(listOf("Maria da Silva"), db.names("allPeople"))
        assertEquals(listOf("Maria da Silva"), db.names("peopleToSplit"))
        assertEquals(listOf("maria da silva"), keys(db, "allPeople"))
        assertEquals(listOf("maria da silva"), keys(db, "peopleToSplit"))
        helper.close()
    }

    @Test
    fun `AN CA-05 a known spelling in allPeople is kept when another spelling joins the split`() = runTest {
        val helper = inMemoryDb()
        helper.writableDatabase.execSQL("INSERT INTO allPeople (name, nameKey) VALUES ('José Pereira', 'jose pereira')")
        val register = RegisterPerson(PersonRepositoryImpl(PersonDao(helper)), StandardTestDispatcher(testScheduler))

        assertEquals("Jose Pereira", (register("Jose Pereira") as Outcome.Success).value.name)
        assertEquals(listOf("José Pereira"), helper.readableDatabase.names("allPeople"))
        assertEquals(listOf("Jose Pereira"), helper.readableDatabase.names("peopleToSplit"))
        assertEquals(listOf("jose pereira"), keys(helper.readableDatabase, "peopleToSplit"))
        helper.close()
    }

    @Test
    fun `AN CA-06 and CA-07 suggestions ignore accents and cedilla, ordered by key`() = runTest {
        val helper = inMemoryDb()
        val db = helper.writableDatabase
        mapOf("José Pereira" to "jose pereira", "Gonçalves Lima" to "goncalves lima", "Maria" to "maria").forEach { (n, k) ->
            db.execSQL("INSERT INTO allPeople (name, nameKey) VALUES (?, ?)", arrayOf(n, k))
        }
        val suggest = SuggestNames(PersonRepositoryImpl(PersonDao(helper)), StandardTestDispatcher(testScheduler))

        assertEquals(listOf("José Pereira"), suggest("jose"))
        assertEquals(listOf("José Pereira"), suggest("JOSÉ"))
        assertEquals(listOf("Gonçalves Lima"), suggest("gonc"))
        assertEquals(listOf("Gonçalves Lima"), suggest("çal"))
        assertEquals(listOf("José Pereira"), suggest("  jose "))

        db.execSQL("DELETE FROM allPeople")
        mapOf("Bruna" to "bruna", "Ágata" to "agata", "alice" to "alice").forEach { (n, k) ->
            db.execSQL("INSERT INTO allPeople (name, nameKey) VALUES (?, ?)", arrayOf(n, k))
        }
        assertEquals(listOf("Ágata", "alice", "Bruna"), suggest("a"))
        helper.close()
    }

    @Test
    fun `AN CA-08 upgrading a v1 database merges duplicate spellings and repoints expenses`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("migration-test.db").also { it.parentFile?.mkdirs(); it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { v1 ->
            v1.execSQL("CREATE TABLE allPeople (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE)")
            v1.execSQL("CREATE TABLE peopleToSplit (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL UNIQUE COLLATE NOCASE)")
            v1.execSQL(
                "CREATE TABLE expenses (_id INTEGER PRIMARY KEY AUTOINCREMENT, amountCents INTEGER NOT NULL CHECK (amountCents > 0), " +
                    "currency TEXT NOT NULL CHECK (currency IN ('BRL','USD')), shared INTEGER NOT NULL CHECK (shared IN (0,1)), " +
                    "payerId INTEGER REFERENCES peopleToSplit(_id), " +
                    "CHECK ((shared = 1 AND payerId IS NULL) OR (shared = 0 AND payerId IS NOT NULL)))",
            )
            v1.execSQL("INSERT INTO allPeople (name) VALUES ('José Pereira'), ('Jose Pereira')")
            v1.execSQL("INSERT INTO peopleToSplit (_id, name) VALUES (1, 'José Pereira'), (2, 'Jose Pereira'), (3, 'Ana')")
            v1.execSQL(
                "INSERT INTO expenses (amountCents, currency, shared, payerId) VALUES " +
                    "(1000, 'BRL', 0, 2), (500, 'BRL', 0, 3), (700, 'BRL', 0, 1), (900, 'BRL', 1, NULL)",
            )
            v1.version = 1
        }

        val helper = BillSplitDbHelper(context, "migration-test.db")
        val db = helper.writableDatabase
        assertEquals(5, db.version) // SDD expense-description: v1 now upgrades straight to the latest schema

        val people = db.rawQuery("SELECT _id, name, nameKey FROM peopleToSplit ORDER BY _id", null).use { c ->
            buildList { while (c.moveToNext()) add(Triple(c.getLong(0), c.getString(1), c.getString(2))) }
        }
        assertEquals(listOf(Triple(1L, "José Pereira", "jose pereira"), Triple(3L, "Ana", "ana")), people)
        val payers = db.rawQuery("SELECT amountCents, payerId FROM expenses ORDER BY _id", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to (if (c.isNull(1)) null else c.getLong(1))) }
        }
        assertEquals(listOf(1000L to 1L, 500L to 3L, 700L to 1L, 900L to null), payers)
        assertEquals(listOf("José Pereira"), db.names("allPeople"))
        assertEquals(listOf("jose pereira"), keys(db, "allPeople"))
        listOf("peopleToSplit", "allPeople").forEach { table ->
            try {
                db.execSQL("INSERT INTO $table (name, nameKey) VALUES ('Jose  Pereira', 'jose pereira')")
                throw AssertionError("UNIQUE on $table.nameKey expected after migration")
            } catch (expected: SQLiteConstraintException) {
                // merged and protected
            }
        }

        val fresh = inMemoryDb()
        assertEquals(schemaOf(fresh.readableDatabase), schemaOf(db))
        fresh.close()
        helper.close()
        file.delete()
    }

    @Test
    fun `AN CA-09 a fresh database rejects a repeated nameKey in both tables`() {
        val helper = inMemoryDb()
        val db = helper.writableDatabase
        listOf("allPeople", "peopleToSplit").forEach { table ->
            db.execSQL("INSERT INTO $table (name, nameKey) VALUES ('José', 'jose')")
            try {
                db.execSQL("INSERT INTO $table (name, nameKey) VALUES ('Jose', 'jose')")
                throw AssertionError("$table should reject a repeated nameKey")
            } catch (expected: SQLiteConstraintException) {
                assertEquals(1, db.count(table))
            }
        }
        helper.close()
    }
}
