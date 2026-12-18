package br.com.trevisansystems.billsplit.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.menu.MainActivity
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** SDD input-safety: IS-02..IS-05, IS-07 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR")
class InputSafetyScreensTest {

    private val app get() = ApplicationProvider.getApplicationContext<BillSplitApp>()

    @Before fun setUp() {
        app.container.io = Dispatchers.Unconfined
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun `IS-02 a double tap in the menu opens a single screen`() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        advance(1000)

        menu.findViewById<View>(R.id.btnSettings).performClick()
        menu.findViewById<View>(R.id.btnSettings).performClick()
        assertNotNull(shadowOf(menu).nextStartedActivity)
        assertNull("second tap ignored", shadowOf(menu).nextStartedActivity)

        advance(1000)
        menu.findViewById<View>(R.id.btnSettings).performClick()
        menu.findViewById<View>(R.id.btnHistory).performClick()
        assertNotNull(shadowOf(menu).nextStartedActivity)
        assertNull("a different button right after is ignored too", shadowOf(menu).nextStartedActivity)
    }

    @Test
    fun `IS-03 the guard releases after the window`() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        advance(1000)

        menu.findViewById<View>(R.id.btnSettings).performClick()
        advance(1000)
        menu.findViewById<View>(R.id.btnSettings).performClick()

        assertNotNull(shadowOf(menu).nextStartedActivity)
        assertNotNull(shadowOf(menu).nextStartedActivity)
    }

    @Test
    fun `IS-04 a double tap on add stores one expense and reports success`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        advance(1000)
        screen.findViewById<EditText>(R.id.etAmount).setText("1500")
        screen.findViewById<CheckBox>(R.id.cbShared).isChecked = true
        idle()
        advance(1000)

        screen.findViewById<View>(R.id.btnAdd).performClick()
        screen.findViewById<View>(R.id.btnAdd).performClick()
        idle()

        // With io Unconfined the first add finishes inside performClick, so one expense would hold even
        // without the guard; what proves the guard is that the second tap never shows an error.
        assertEquals(1, runBlocking { app.container.listExpenseLines()() }.size)
        assertEquals(screen.getString(R.string.expense_done), screen.findViewById<TextView>(R.id.tvFeedback).text.toString())
    }

    @Test
    fun `IS-05 a double tap on the people list keeps it open`() {
        runBlocking { app.container.registerPerson()("Maria"); app.container.registerPerson()("Pedro") }
        val screen = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()
        advance(1000)

        screen.findViewById<View>(R.id.btnShowRegistered).performClick()
        screen.findViewById<View>(R.id.btnShowRegistered).performClick()
        idle()

        assertEquals(View.VISIBLE, screen.findViewById<View>(R.id.llRegistered).visibility)
    }

    @Test
    fun `IS-07 pasting into the name and amount fields does nothing`() {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        val register = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()
        val name = register.findViewById<EditText>(R.id.etName)
        clipboard.setPrimaryClip(ClipData.newPlainText("name", "Maria"))
        name.requestFocus()
        name.onTextContextMenuItem(android.R.id.paste)
        idle()
        assertEquals("", name.text.toString())
        name.setText("Ana"); name.setSelection(3)
        name.onTextContextMenuItem(android.R.id.paste)
        val drop = androidx.core.view.ContentInfoCompat.Builder(ClipData.newPlainText("drag", "Pedro"), androidx.core.view.ContentInfoCompat.SOURCE_DRAG_AND_DROP).build()
        androidx.core.view.ViewCompat.performReceiveContent(name, drop)
        idle()
        assertEquals("Ana", name.text.toString())

        val expense = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        val amount = expense.findViewById<EditText>(R.id.etAmount)
        clipboard.setPrimaryClip(ClipData.newPlainText("amount", "1234"))
        amount.requestFocus()
        amount.onTextContextMenuItem(android.R.id.paste)
        idle()
        assertEquals("", amount.text.toString())
        amount.setText("450"); idle()
        amount.onTextContextMenuItem(android.R.id.paste)
        idle()
        assertEquals("4,50", amount.text.toString())
    }

    @Test
    fun `IS-12 back and then a forward button in the same window closes and opens nothing`() {
        val screen = Robolectric.buildActivity(br.com.trevisansystems.billsplit.ui.split.SplitActivity::class.java).setup().get()
        advance(1000)

        screen.findViewById<View>(R.id.btnBack).performClick()
        screen.findViewById<View>(R.id.btnNewSplit).performClick()
        idle()

        org.junit.Assert.assertTrue(screen.isFinishing)
        assertNull("no confirmation opened from a closing screen", screen.supportFragmentManager.findFragmentByTag(ConfirmDialog.TAG))
    }

    @Test
    fun `IS-13 two taps on a dialog's confirm deliver one answer`() {
        val screen = Robolectric.buildActivity(br.com.trevisansystems.billsplit.ui.split.SplitActivity::class.java).setup().get()
        advance(1000)
        var answers = 0
        screen.supportFragmentManager.setFragmentResultListener("probe", screen) { _, _ -> answers++ }
        ConfirmDialog.show(screen.supportFragmentManager, "?", "ok", "probe")
        val dialog = (screen.supportFragmentManager.findFragmentByTag(ConfirmDialog.TAG) as androidx.fragment.app.DialogFragment).requireDialog()
        advance(1000)

        dialog.findViewById<View>(R.id.btnConfirm).performClick()
        dialog.findViewById<View>(R.id.btnConfirm).performClick()
        idle()

        assertEquals(1, answers)

        val register = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()
        var deletes = 0
        register.supportFragmentManager.setFragmentResultListener(br.com.trevisansystems.billsplit.ui.people.DeletePersonDialog.REQUEST, register) { _, _ -> deletes++ }
        br.com.trevisansystems.billsplit.ui.people.DeletePersonDialog.newInstance("Maria").showNow(register.supportFragmentManager, "probe")
        val delete = (register.supportFragmentManager.findFragmentByTag("probe") as androidx.fragment.app.DialogFragment).requireDialog()
        advance(1000)
        delete.findViewById<View>(R.id.btnDeleteConfirm).performClick()
        delete.findViewById<View>(R.id.btnDeleteConfirm).performClick()
        idle()
        assertEquals(1, deletes)
    }

    @Test
    fun `IS-15 the keyboard Done and the register button share the guard`() {
        val screen = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()
        advance(1000)
        val name = screen.findViewById<EditText>(R.id.etName)
        name.setText("Ana")
        idle()

        name.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_DONE)
        screen.findViewById<View>(R.id.btnRegister).performClick()
        idle()

        assertEquals(screen.getString(R.string.register_done, "Ana"), screen.findViewById<TextView>(R.id.tvFeedback).text.toString())
    }
}
