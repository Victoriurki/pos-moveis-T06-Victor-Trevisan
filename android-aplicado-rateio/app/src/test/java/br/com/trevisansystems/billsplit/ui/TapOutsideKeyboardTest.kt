package br.com.trevisansystems.billsplit.ui

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** SDD tap-outside-keyboard: KB-01..KB-04 */
@RunWith(RobolectricTestRunner::class)
class TapOutsideKeyboardTest {

    private val app get() = ApplicationProvider.getApplicationContext<BillSplitApp>()

    @Before fun setUp() {
        app.container.io = Dispatchers.Unconfined
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun imm(activity: Activity) = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private fun focusWithKeyboard(activity: Activity, field: EditText) {
        field.requestFocus()
        imm(activity).showSoftInput(field, 0)
        idle()
        assertTrue(field.hasFocus())
        assertTrue(shadowOf(imm(activity)).isSoftInputVisible)
    }

    /** Center of [target] in window coordinates (the decor sits at 0,0). */
    private fun touch(activity: Activity, target: View, action: Int) {
        val at = IntArray(2).also { target.getLocationInWindow(it) }
        val x = at[0] + target.width / 2f
        val y = at[1] + target.height / 2f
        val time = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(time, time, action, x, y, 0)
        activity.dispatchTouchEvent(event)
        event.recycle()
        idle()
    }

    private fun tap(activity: Activity, target: View) {
        touch(activity, target, MotionEvent.ACTION_DOWN)
        touch(activity, target, MotionEvent.ACTION_UP)
    }

    @Test
    fun `KB-01 touching outside the focused field hides the keyboard`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        val amount = screen.findViewById<EditText>(R.id.etAmount)
        focusWithKeyboard(screen, amount)

        touch(screen, screen.findViewById(R.id.tvPayerLabel), MotionEvent.ACTION_DOWN)

        assertFalse(shadowOf(imm(screen)).isSoftInputVisible)
        assertFalse(amount.hasFocus())
    }

    @Test
    fun `KB-02 touching inside the field keeps the keyboard`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        val amount = screen.findViewById<EditText>(R.id.etAmount)
        focusWithKeyboard(screen, amount)

        touch(screen, amount, MotionEvent.ACTION_DOWN)

        assertTrue(shadowOf(imm(screen)).isSoftInputVisible)
        assertTrue(amount.hasFocus())
    }

    @Test
    fun `KB-03 the same touch still reaches the control outside`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        val amount = screen.findViewById<EditText>(R.id.etAmount)
        val shared = screen.findViewById<CheckBox>(R.id.cbShared)
        focusWithKeyboard(screen, amount)

        tap(screen, shared)

        assertFalse(shadowOf(imm(screen)).isSoftInputVisible)
        assertTrue(shared.isChecked)
    }

    @Test
    fun `KB-04 register screen hides the keyboard on an outside touch`() {
        val screen = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()
        val name = screen.findViewById<EditText>(R.id.etName)
        focusWithKeyboard(screen, name)

        touch(screen, screen.findViewById(R.id.btnRegister), MotionEvent.ACTION_DOWN)

        assertFalse(shadowOf(imm(screen)).isSoftInputVisible)
        assertFalse(name.hasFocus())
    }
}
