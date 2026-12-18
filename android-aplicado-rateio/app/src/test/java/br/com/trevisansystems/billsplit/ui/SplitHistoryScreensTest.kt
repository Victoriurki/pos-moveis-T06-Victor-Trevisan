package br.com.trevisansystems.billsplit.ui

import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.domain.Currency
import br.com.trevisansystems.billsplit.domain.Money
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.domain.Person
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.history.HistoryActivity
import br.com.trevisansystems.billsplit.ui.menu.MainActivity
import br.com.trevisansystems.billsplit.ui.split.SplitActivity
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SDD split-history: HS-12..HS-16 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR")
class SplitHistoryScreensTest {

    private val app get() = ApplicationProvider.getApplicationContext<BillSplitApp>()

    @Before fun setUp() {
        app.container.io = Dispatchers.Unconfined
    }

    /** Runs pending work and lets a user-like pause pass, so the next tap is outside the click guard (SDD input-safety). */
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))

    /** Example of the assignment (Maria 20, Jose 30, Pedro 20) in the active split. */
    private fun example() = runBlocking {
        val c = app.container
        c.registerPerson()("Maria")
        val jose = (c.registerPerson()("José") as Outcome.Success<Person>).value
        c.registerPerson()("Pedro")
        c.addExpense()("45,00", true, null)
        c.addExpense()("15,00", true, null)
        c.addExpense()("10,00", false, jose.id)
    }

    private fun FragmentActivity.confirmation(): android.app.Dialog =
        checkNotNull(supportFragmentManager.findFragmentByTag(ConfirmDialog.TAG) as DialogFragment?).requireDialog()

    private fun android.app.Dialog.message() = findViewById<TextView>(R.id.tvConfirmMessage).text.toString()

    private fun HistoryActivity.rowOf(number: Long): View {
        val list = findViewById<LinearLayout>(R.id.llHistory)
        val title = getString(R.string.history_split_title, number)
        return (0 until list.childCount).map { list.getChildAt(it) }
            .single { it.findViewById<TextView>(R.id.tvSplitTitle).text.toString() == title }
    }

    private fun View.auditTexts(): List<String> {
        val log = findViewById<LinearLayout>(R.id.llAudit)
        if (log.visibility != View.VISIBLE) return emptyList()
        return (0 until log.childCount).map { (log.getChildAt(it) as TextView).text.toString() }
    }

    @Test
    fun `HS-12 the menu opens the split history`() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup().get()

        menu.findViewById<View>(R.id.btnHistory).performClick()

        assertEquals(HistoryActivity::class.java.name, shadowOf(menu).nextStartedActivity.component?.className)
    }

    @Test
    fun `HS-13 new split explains itself, cancel keeps everything, confirm empties the split`() {
        example()
        val screen = Robolectric.buildActivity(SplitActivity::class.java).setup().get()
        idle()

        screen.findViewById<Button>(R.id.btnNewSplit).performClick(); idle()
        assertEquals(screen.getString(R.string.split_new_message), screen.confirmation().message())
        screen.confirmation().findViewById<View>(R.id.btnCancel).performClick(); idle()
        assertEquals(3, screen.findViewById<RecyclerView>(R.id.rvShares).adapter?.itemCount)

        screen.findViewById<Button>(R.id.btnNewSplit).performClick(); idle()
        screen.confirmation().findViewById<View>(R.id.btnConfirm).performClick(); idle()

        assertTrue("back to the menu", screen.isFinishing)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            val back = br.com.trevisansystems.billsplit.ui.motion.TransitionSpec.of(br.com.trevisansystems.billsplit.ui.motion.NavDirection.BACK)
            assertEquals(back.first, shadowOf(screen).getOverriddenActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_CLOSE)?.enterAnim)
        }
        assertEquals(1, runBlocking { app.container.listSplitHistory()() }.size)
    }

    @Test
    fun `HS-14 an expense can be undone from the list`() {
        example()
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        idle()
        val list = screen.findViewById<LinearLayout>(R.id.llExpenses)
        assertEquals(3, list.childCount)
        val tenText = screen.getString(R.string.expense_line_paid, Money.format(1000, Currency.BRL), "José")
        val row = (0 until list.childCount).map { list.getChildAt(it) }
            .single { it.findViewById<TextView>(R.id.tvExpense).text.toString() == tenText }

        row.findViewById<View>(R.id.btnUndo).performClick(); idle()
        assertEquals(screen.getString(R.string.expense_undo_message, tenText), screen.confirmation().message())
        screen.confirmation().findViewById<View>(R.id.btnConfirm).performClick(); idle()

        assertEquals(2, list.childCount)
        assertEquals(screen.getString(R.string.expense_undone), screen.findViewById<TextView>(R.id.tvFeedback).text.toString())
    }

    @Test
    fun `HS-15 history shows the log of an archived split and resumes it`() {
        example()
        runBlocking { app.container.startNewSplit()(); app.container.registerPerson()("Ana") }
        val screen = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        idle()
        val titles = screen.findViewById<LinearLayout>(R.id.llHistory).let { list ->
            (0 until list.childCount).map { list.getChildAt(it).findViewById<TextView>(R.id.tvSplitTitle).text.toString() }
        }
        assertEquals(listOf(screen.getString(R.string.history_split_title, 2L), screen.getString(R.string.history_split_title, 1L)), titles)
        assertEquals(View.VISIBLE, screen.rowOf(2).findViewById<View>(R.id.tvActiveBadge).visibility)
        assertEquals(View.GONE, screen.rowOf(1).findViewById<View>(R.id.tvActiveBadge).visibility)

        screen.rowOf(1).findViewById<View>(R.id.splitHeader).performClick(); idle()
        assertTrue(screen.rowOf(1).auditTexts().any { it.endsWith(screen.getString(R.string.audit_person_added, "Maria")) })

        screen.rowOf(1).findViewById<View>(R.id.btnResume).performClick(); idle()
        assertEquals(screen.getString(R.string.history_resume_message, 1L), screen.confirmation().message())
        screen.confirmation().findViewById<View>(R.id.btnConfirm).performClick(); idle()

        assertEquals(View.VISIBLE, screen.rowOf(1).findViewById<View>(R.id.tvActiveBadge).visibility)
        assertEquals(View.GONE, screen.rowOf(2).findViewById<View>(R.id.tvActiveBadge).visibility)
    }

    @Test
    fun `HS-16 an expanded row survives rotation and the in-place language change`() {
        example()
        runBlocking { app.container.startNewSplit()(); app.container.registerPerson()("Ana") }
        val controller = Robolectric.buildActivity(HistoryActivity::class.java).setup()
        idle()
        controller.get().rowOf(1).findViewById<View>(R.id.splitHeader).performClick(); idle()

        controller.recreate(); idle()
        assertFalse(controller.get().rowOf(1).auditTexts().isEmpty())

        val before = controller.get()
        val config = Configuration(before.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        controller.configurationChange(config); idle()

        val english = app.createConfigurationContext(config)
        assertTrue(before.rowOf(1).auditTexts().any { it.endsWith(english.getString(R.string.audit_person_added, "Maria")) })
        assertEquals(english.getString(R.string.history_resume), before.rowOf(1).findViewById<Button>(R.id.btnResume).text.toString())
    }

    @Test
    fun `HS-24 an empty history says so`() {
        val screen = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        idle()

        val empty = screen.findViewById<TextView>(R.id.tvHistoryEmpty)
        assertEquals(View.VISIBLE, empty.visibility)
        assertEquals(screen.getString(R.string.history_empty), empty.text.toString())
    }

    @Test
    fun `HS-25 only the header toggles and it announces its state`() {
        example()
        val screen = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        idle()
        val header = { screen.rowOf(1).findViewById<View>(R.id.splitHeader) }
        assertFalse(screen.rowOf(1).isClickable)
        assertEquals(screen.getString(R.string.history_collapsed), androidx.core.view.ViewCompat.getStateDescription(header()))

        header().performClick(); idle()
        assertEquals(screen.getString(R.string.history_expanded), androidx.core.view.ViewCompat.getStateDescription(header()))

        val log = screen.rowOf(1).findViewById<LinearLayout>(R.id.llAudit)
        log.getChildAt(0).performClick(); idle()
        assertEquals(View.VISIBLE, screen.rowOf(1).findViewById<View>(R.id.llAudit).visibility)
    }

    @Test
    fun `DS-06 the expense screen takes an optional description and shows it in the list`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        idle()
        val field = screen.findViewById<EditText>(R.id.etDescription)
        assertEquals(screen.getString(R.string.expense_description_hint), field.hint.toString())
        assertEquals(140, (field.filters.single { it is android.text.InputFilter.LengthFilter } as android.text.InputFilter.LengthFilter).max)

        screen.findViewById<EditText>(R.id.etAmount).setText("4500")
        field.setText("Jantar")
        screen.findViewById<android.widget.CheckBox>(R.id.cbShared).isChecked = true
        idle()
        screen.findViewById<View>(R.id.btnAdd).performClick(); idle()

        val line = screen.findViewById<LinearLayout>(R.id.llExpenses).getChildAt(0).findViewById<TextView>(R.id.tvExpense).text.toString()
        assertEquals(screen.getString(R.string.expense_line_described, screen.getString(R.string.expense_line_shared, Money.format(4500, Currency.BRL)), "Jantar"), line)

        val clipboard = app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("d", "colado"))
        field.requestFocus()
        field.onTextContextMenuItem(android.R.id.paste); idle()
        assertEquals("", field.text.toString())
    }

    @Test
    fun `DS-07 the history log shows the description`() {
        runBlocking {
            app.container.registerPerson()("Maria")
            app.container.addExpense()("45,00", true, null, description = "Jantar")
            app.container.startNewSplit()()
            app.container.registerPerson()("Ana")
        }
        val screen = Robolectric.buildActivity(HistoryActivity::class.java).setup().get()
        idle()
        screen.rowOf(1).findViewById<View>(R.id.splitHeader).performClick(); idle()

        assertTrue(screen.rowOf(1).auditTexts().any { it.endsWith(" — Jantar") })
    }

    private fun SplitActivity.shareRowOf(name: String): View {
        val list = findViewById<RecyclerView>(R.id.rvShares)
        return (0 until list.childCount).map { list.getChildAt(it) }
            .single { it.findViewById<TextView>(R.id.tvName).text.toString() == name }
    }

    private fun View.breakdown(): List<String> {
        val box = findViewById<LinearLayout>(R.id.llBreakdown)
        if (box.visibility != View.VISIBLE) return emptyList()
        return (0 until box.childCount).map { (box.getChildAt(it) as TextView).text.toString() }
    }

    private fun describedExample() = runBlocking {
        val c = app.container
        c.registerPerson()("Maria")
        val jose = (c.registerPerson()("José") as Outcome.Success<Person>).value
        c.registerPerson()("Pedro")
        c.addExpense()("45,00", true, null, description = "Jantar")
        c.addExpense()("15,00", true, null)
        c.addExpense()("10,00", false, jose.id, description = "Bebida")
    }

    @Test
    fun `SB-06 tapping a person shows what makes up the amount`() {
        describedExample()
        val screen = Robolectric.buildActivity(SplitActivity::class.java).setup().get()
        idle()

        screen.shareRowOf("José").findViewById<View>(R.id.shareHeader).performClick(); idle()

        val brl = { cents: Long -> Money.format(cents, Currency.BRL) }
        assertEquals(
            listOf(
                screen.getString(R.string.split_item_described, "Jantar", screen.getString(R.string.split_item_shared, brl(4500), 3, brl(1500))),
                screen.getString(R.string.split_item_shared, brl(1500), 3, brl(500)),
                screen.getString(R.string.split_item_described, "Bebida", screen.getString(R.string.split_item_own, brl(1000))),
            ),
            screen.shareRowOf("José").breakdown(),
        )
        assertEquals("Jantar — Compartilhada: R$ 45,00 ÷ 3 = R$ 15,00", screen.shareRowOf("José").breakdown().first().replace('\u00A0', ' '))
        assertEquals(screen.getString(R.string.history_expanded),
            androidx.core.view.ViewCompat.getStateDescription(screen.shareRowOf("José").findViewById(R.id.shareHeader)))

        screen.shareRowOf("José").findViewById<View>(R.id.shareHeader).performClick(); idle()
        assertTrue(screen.shareRowOf("José").breakdown().isEmpty())
    }

    @Test
    fun `SB-07 leftover cents are explained`() {
        runBlocking {
            val c = app.container
            c.registerPerson()("Ana"); c.registerPerson()("Bia"); c.registerPerson()("Caio")
            c.addExpense()("10,00", true, null); c.addExpense()("10,00", true, null)
        }
        val screen = Robolectric.buildActivity(SplitActivity::class.java).setup().get()
        idle()

        screen.shareRowOf("Ana").findViewById<View>(R.id.shareHeader).performClick(); idle()

        assertEquals(screen.getString(R.string.split_item_rounding, Money.format(1, Currency.BRL)), screen.shareRowOf("Ana").breakdown().last())
        screen.findViewById<RecyclerView>(R.id.rvShares).scrollToPosition(2); idle() // Ana open pushes Caio below the fold
        screen.shareRowOf("Caio").findViewById<View>(R.id.shareHeader).performClick(); idle()
        assertTrue(screen.shareRowOf("Caio").breakdown().none { it.startsWith(screen.getString(R.string.split_item_rounding, "").trim().substringBefore(":")) })
    }

    @Test
    fun `SB-08 the open person survives rotation and the language change`() {
        describedExample()
        val controller = Robolectric.buildActivity(SplitActivity::class.java).setup()
        idle()
        controller.get().shareRowOf("José").findViewById<View>(R.id.shareHeader).performClick(); idle()

        controller.recreate(); idle()
        assertEquals(3, controller.get().shareRowOf("José").breakdown().size)

        val config = Configuration(controller.get().resources.configuration).apply { setLocale(Locale.ENGLISH) }
        controller.configurationChange(config); idle()
        val english = app.createConfigurationContext(config)
        assertEquals(
            english.getString(R.string.split_item_described, "Bebida", english.getString(R.string.split_item_own, Money.format(1000, Currency.BRL))),
            controller.get().shareRowOf("José").breakdown().last(),
        )
        val portuguese = app.createConfigurationContext(Configuration(config).apply { setLocale(Locale.forLanguageTag("pt-BR")) })
        assertTrue("really translated", english.getString(R.string.split_item_own, "x") != portuguese.getString(R.string.split_item_own, "x"))
    }

    @Test
    fun `SB-10 a person with nothing to pay says so`() {
        runBlocking {
            val c = app.container
            c.registerPerson()("Ana")
            val bia = (c.registerPerson()("Bia") as Outcome.Success<Person>).value
            c.addExpense()("10,00", false, bia.id)
        }
        val screen = Robolectric.buildActivity(SplitActivity::class.java).setup().get()
        idle()

        screen.shareRowOf("Ana").findViewById<View>(R.id.shareHeader).performClick(); idle()

        assertEquals(listOf(screen.getString(R.string.split_item_nothing)), screen.shareRowOf("Ana").breakdown())
    }
}
