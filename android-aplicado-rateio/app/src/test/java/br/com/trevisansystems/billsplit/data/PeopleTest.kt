package br.com.trevisansystems.billsplit.data

import br.com.trevisansystems.billsplit.data.dao.PersonDao
import br.com.trevisansystems.billsplit.data.db.BillSplitDbHelper
import br.com.trevisansystems.billsplit.data.repository.PersonRepositoryImpl
import br.com.trevisansystems.billsplit.domain.AppError
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.usecase.RegisterPerson
import br.com.trevisansystems.billsplit.domain.usecase.SuggestNames
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** CA-08, CA-09, CA-10, CA-11, CA-12 */
@RunWith(RobolectricTestRunner::class)
class PeopleTest {

    private lateinit var helper: BillSplitDbHelper

    @Before fun setUp() { helper = inMemoryDb() }
    @After fun tearDown() { helper.close() }

    private fun repo() = PersonRepositoryImpl(PersonDao(helper))

    @Test
    fun `CA-08 registers a trimmed name in both tables`() = runTest {
        val register = RegisterPerson(repo(), StandardTestDispatcher(testScheduler))

        val outcome = register("  Maria da Silva ")

        assertEquals("Maria da Silva", (outcome as Outcome.Success).value.name)
        assertEquals(listOf("Maria da Silva"), helper.readableDatabase.names("allPeople"))
        assertEquals(listOf("Maria da Silva"), helper.readableDatabase.names("peopleToSplit"))
    }

    @Test
    fun `CA-09 blank name fails and writes nothing`() = runTest {
        val register = RegisterPerson(repo(), StandardTestDispatcher(testScheduler))

        assertEquals(Outcome.Failure(AppError.EMPTY_NAME), register("   "))
        assertEquals(0, helper.readableDatabase.count("allPeople"))
        assertEquals(0, helper.readableDatabase.count("peopleToSplit"))
    }

    @Test
    fun `CA-10 case-insensitive duplicate in the split fails`() = runTest {
        val register = RegisterPerson(repo(), StandardTestDispatcher(testScheduler))
        assertEquals("Maria da Silva", (register("Maria da Silva") as Outcome.Success).value.name)

        assertEquals(Outcome.Failure(AppError.PERSON_ALREADY_REGISTERED), register("maria da silva"))
        assertEquals(listOf("Maria da Silva"), helper.readableDatabase.names("allPeople"))
        assertEquals(listOf("Maria da Silva"), helper.readableDatabase.names("peopleToSplit"))
    }

    @Test
    fun `CA-11 known name joins the split without duplicating allPeople`() = runTest {
        helper.writableDatabase.execSQL("INSERT INTO allPeople (name, nameKey) VALUES ('Jose Pereira', 'jose pereira')")
        val register = RegisterPerson(repo(), StandardTestDispatcher(testScheduler))

        assertEquals("Jose Pereira", (register("Jose Pereira") as Outcome.Success).value.name)
        assertEquals(listOf("Jose Pereira"), helper.readableDatabase.names("allPeople"))
        assertEquals(listOf("Jose Pereira"), helper.readableDatabase.names("peopleToSplit"))
    }

    @Test
    fun `CA-12 suggests allPeople names containing the query, alphabetically`() = runTest {
        val db = helper.writableDatabase
        listOf("Pedro Lima", "Maria da Silva", "Jose Pereira").forEach {
            db.execSQL("INSERT INTO allPeople (name, nameKey) VALUES (?, ?)", arrayOf(it, it.lowercase()))
        }
        val suggest = SuggestNames(repo(), StandardTestDispatcher(testScheduler))

        assertEquals(listOf("Maria da Silva", "Pedro Lima"), suggest("ma"))
        assertEquals(listOf("Maria da Silva"), suggest("SILVA"))
        assertEquals(emptyList<String>(), suggest(""))
        assertEquals(emptyList<String>(), suggest("xyz"))

        (1..12).forEach { db.execSQL("INSERT INTO allPeople (name, nameKey) VALUES (?, ?)", arrayOf("Ana %02d".format(it), "ana %02d".format(it))) }
        assertEquals((1..10).map { "Ana %02d".format(it) }, suggest("ana"))
    }
}
