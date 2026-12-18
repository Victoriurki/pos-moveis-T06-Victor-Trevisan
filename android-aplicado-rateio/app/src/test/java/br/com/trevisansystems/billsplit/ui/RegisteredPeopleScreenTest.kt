package br.com.trevisansystems.billsplit.ui

import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.DialogFragment
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.ui.people.DeletePersonDialog
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** SDD registered-people-list: RP-06..RP-12, RP-16, RP-17, RP-22, RP-23 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR")
class RegisteredPeopleScreenTest {

    private val app get() = ApplicationProvider.getApplicationContext<BillSplitApp>()

    @Before fun setUp() {
        app.container.io = Dispatchers.Unconfined
    }

    /** Runs pending work and lets a user-like pause pass, so the next tap is outside the click guard (SDD input-safety). */
    private fun idle() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700))

    private fun register(vararg names: String) = runBlocking { names.forEach { app.container.registerPerson()(it) } }

    private fun open(): ActivityController<RegisterPersonActivity> =
        Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().also { idle() }

    private fun RegisterPersonActivity.toggle() = findViewById<Button>(R.id.btnShowRegistered)
    private fun RegisterPersonActivity.empty() = findViewById<TextView>(R.id.tvRegisteredEmpty)
    private fun RegisterPersonActivity.list() = findViewById<LinearLayout>(R.id.llRegistered)
    private fun RegisterPersonActivity.rows(): List<String> {
        if (list().visibility != View.VISIBLE) return emptyList()
        return (0 until list().childCount).map { list().getChildAt(it).findViewById<TextView>(R.id.tvName).text.toString() }
    }
    private fun RegisterPersonActivity.deleteButtonOf(name: String): View {
        val row = (0 until list().childCount).map { list().getChildAt(it) }
            .single { it.findViewById<TextView>(R.id.tvName).text.toString() == name }
        return row.findViewById(R.id.btnDelete)
    }

    private fun RegisterPersonActivity.confirmation(): DialogFragment? =
        supportFragmentManager.findFragmentByTag(DeletePersonDialog.TAG) as DialogFragment?

    private fun switchToEnglish(controller: ActivityController<RegisterPersonActivity>) {
        val config = Configuration(controller.get().resources.configuration).apply { setLocale(Locale.ENGLISH) }
        controller.configurationChange(config)
        idle()
    }

    @Test
    fun `RP-06 the button shows the count and the list starts hidden`() {
        register("Maria", "Pedro")
        val screen = open().get()

        assertEquals(screen.getString(R.string.register_list_show, 2), screen.toggle().text.toString())
        assertEquals(View.GONE, screen.list().visibility)
        assertEquals(View.GONE, screen.empty().visibility)
    }

    @Test
    fun `RP-07 the button opens the list in key order and closes it`() {
        register("Bruna", "Ágata", "alice")
        val screen = open().get()

        screen.toggle().performClick(); idle()
        assertEquals(listOf("Ágata", "alice", "Bruna"), screen.rows())
        assertEquals(View.GONE, screen.empty().visibility)
        assertEquals(screen.getString(R.string.register_list_hide), screen.toggle().text.toString())

        screen.toggle().performClick(); idle()
        assertEquals(View.GONE, screen.list().visibility)
    }

    @Test
    fun `RP-08 an empty list says nobody was registered`() {
        val screen = open().get()
        assertEquals(screen.getString(R.string.register_list_show, 0), screen.toggle().text.toString())

        screen.toggle().performClick(); idle()

        assertEquals(View.VISIBLE, screen.empty().visibility)
        assertEquals(screen.getString(R.string.register_list_empty), screen.empty().text.toString())
    }

    @Test
    fun `RP-09 registering on screen adds the row and keeps the list open`() {
        register("Maria", "Pedro")
        val screen = open().get()
        screen.toggle().performClick(); idle()

        screen.findViewById<AutoCompleteTextView>(R.id.etName).setText("Ana")
        screen.findViewById<View>(R.id.btnRegister).performClick(); idle()

        assertEquals(listOf("Ana", "Maria", "Pedro"), screen.rows())
        screen.toggle().performClick(); idle()
        assertEquals(screen.getString(R.string.register_list_show, 3), screen.toggle().text.toString())
    }

    @Test
    fun `RP-10 open list survives the in-place language change`() {
        register("Maria", "Pedro")
        val controller = open()
        controller.get().toggle().performClick(); idle()
        val before = controller.get()

        switchToEnglish(controller)

        assertSame(before, controller.get())
        assertEquals(listOf("Maria", "Pedro"), before.rows())
        assertEquals(before.getString(R.string.register_list_hide), before.toggle().text.toString())
        val english = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) })
        assertEquals(english.getString(R.string.register_list_hide), before.toggle().text.toString())
    }

    @Test
    fun `RP-11 re-rendering or resubscribing does not reopen the suggestions dropdown`() {
        register("Maria", "Marcos")
        val controller = open()
        val field = controller.get().findViewById<AutoCompleteTextView>(R.id.etName)
        field.requestFocus()
        field.setText("Ma"); idle()
        assertTrue("control: the environment shows the popup", field.isPopupShowing)

        switchToEnglish(controller)
        val newField = controller.get().findViewById<AutoCompleteTextView>(R.id.etName)
        newField.requestFocus()
        assertTrue(newField.hasFocus())
        controller.pause().stop().restart().start().resume(); idle()

        assertFalse("same suggestions must not reopen the popup", newField.isPopupShowing)
        newField.setText("Marc"); idle()
        assertTrue("a different list opens it", newField.isPopupShowing)
    }

    @Test
    fun `RP-12 open list survives a rotation`() {
        register("Maria", "Pedro")
        val controller = open()
        controller.get().toggle().performClick(); idle()

        controller.recreate(); idle()

        val screen = controller.get()
        assertEquals(listOf("Maria", "Pedro"), screen.rows())
        assertEquals(screen.getString(R.string.register_list_hide), screen.toggle().text.toString())
    }

    @Test
    fun `RP-16 delete asks for confirmation and cancel changes nothing`() {
        register("Maria", "Pedro")
        val screen = open().get()
        screen.toggle().performClick(); idle()

        screen.deleteButtonOf("Maria").performClick(); idle()
        val dialog = checkNotNull(screen.confirmation()).requireDialog()
        assertTrue(dialog.isShowing)
        assertEquals(screen.getString(R.string.register_delete_message, "Maria"),
            dialog.findViewById<TextView>(R.id.tvDeleteMessage).text.toString())

        dialog.findViewById<View>(R.id.btnDeleteCancel).performClick(); idle()

        assertFalse(dialog.isShowing)
        assertEquals(listOf("Maria", "Pedro"), screen.rows())
        assertEquals(listOf("Maria", "Pedro"), runBlocking { app.container.listRegisteredNames()() })
        assertEquals(screen.getString(R.string.register_delete_action, "Maria"), screen.deleteButtonOf("Maria").contentDescription)
    }

    @Test
    fun `RP-17 confirming removes the row and reports it`() {
        register("Maria", "Pedro")
        val screen = open().get()
        screen.toggle().performClick(); idle()

        screen.deleteButtonOf("Maria").performClick(); idle()
        checkNotNull(screen.confirmation()).requireDialog().findViewById<View>(R.id.btnDeleteConfirm).performClick(); idle()

        assertEquals(listOf("Pedro"), screen.rows())
        assertEquals(screen.getString(R.string.register_deleted, "Maria"), screen.findViewById<TextView>(R.id.tvFeedback).text.toString())
        screen.toggle().performClick(); idle()
        assertEquals(screen.getString(R.string.register_list_show, 1), screen.toggle().text.toString())
    }

    @Test
    fun `RP-22 the confirmation survives a rotation and still deletes`() {
        register("Maria", "Pedro")
        val controller = open()
        controller.get().toggle().performClick(); idle()
        controller.get().deleteButtonOf("Maria").performClick(); idle()

        controller.recreate(); idle()

        val screen = controller.get()
        val dialog = checkNotNull(screen.confirmation()).requireDialog()
        assertEquals(screen.getString(R.string.register_delete_message, "Maria"),
            dialog.findViewById<TextView>(R.id.tvDeleteMessage).text.toString())
        dialog.findViewById<View>(R.id.btnDeleteConfirm).performClick(); idle()
        assertEquals(listOf("Pedro"), screen.rows())
    }

    @Test
    fun `RP-23 a double tap opens a single confirmation`() {
        register("Maria", "Pedro")
        val screen = open().get()
        screen.toggle().performClick(); idle()

        screen.deleteButtonOf("Maria").performClick()
        screen.deleteButtonOf("Maria").performClick(); idle()

        assertEquals(1, screen.supportFragmentManager.fragments.count { it is DeletePersonDialog })
        checkNotNull(screen.confirmation()).requireDialog().findViewById<View>(R.id.btnDeleteCancel).performClick(); idle()
        assertNull(screen.confirmation())
    }
}
