package br.com.trevisansystems.billsplit.ui

import android.app.Activity
import android.os.Looper
import android.view.View
import android.widget.AutoCompleteTextView
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.domain.Outcome
import br.com.trevisansystems.billsplit.ui.PassThroughAdapter
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.menu.MainActivity
import br.com.trevisansystems.billsplit.ui.motion.NavDirection
import br.com.trevisansystems.billsplit.ui.motion.TransitionSpec
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import br.com.trevisansystems.billsplit.ui.settings.SettingsActivity
import br.com.trevisansystems.billsplit.ui.split.SplitActivity
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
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

/** CA-28, CA-29, CA-30, CA-31, CA-32, CA-38, CA-39, CA-43, CA-45 */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {

    private val app get() = ApplicationProvider.getApplicationContext<BillSplitApp>()

    @Before fun setUp() {
        // Run use cases on the calling (main) thread so Robolectric's looper sees every result.
        app.container.io = Dispatchers.Unconfined
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun `CA-28 menu buttons open the four screens`() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val expected = mapOf(
            R.id.btnRegisterPeople to RegisterPersonActivity::class.java,
            R.id.btnAddExpense to AddExpenseActivity::class.java,
            R.id.btnSplit to SplitActivity::class.java,
            R.id.btnSettings to SettingsActivity::class.java,
        )
        expected.forEach { (button, screen) ->
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(700)) // a user-like pause between taps (input-safety)
            menu.findViewById<View>(button).performClick()
            assertEquals(screen.name, shadowOf(menu).nextStartedActivity.component?.className)
        }
    }

    @Test
    fun `CA-29 shared checkbox disables the payer spinner`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        val shared = screen.findViewById<CheckBox>(R.id.cbShared)
        val payer = screen.findViewById<Spinner>(R.id.spPayer)
        assertTrue(payer.isEnabled)

        shared.performClick(); idle()
        assertFalse(payer.isEnabled)

        shared.performClick(); idle()
        assertTrue(payer.isEnabled)
    }

    @Test
    fun `CA-30 split screen lists each person with the amount`() {
        val c = app.container
        runBlocking {
            c.registerPerson()("Maria da Silva")
            val jose = (c.registerPerson()("Jose Pereira") as Outcome.Success).value.id
            c.registerPerson()("Pedro Lima")
            c.addExpense()("45,00", true, null)
            c.addExpense()("15,00", true, null)
            c.addExpense()("10,00", false, jose)
        }

        val screen = Robolectric.buildActivity(SplitActivity::class.java).setup().get()
        idle()
        val list = screen.findViewById<RecyclerView>(R.id.rvShares)
        list.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY))
        list.layout(0, 0, 1080, 2400)

        assertEquals(3, list.adapter?.itemCount)
        val texts = (0 until list.childCount).map { i ->
            val row = list.getChildAt(i)
            row.findViewById<TextView>(R.id.tvName).text.toString() to row.findViewById<TextView>(R.id.tvAmount).text.toString()
        }
        assertEquals(listOf("Maria da Silva" to "R$ 20,00", "Jose Pereira" to "R$ 30,00", "Pedro Lima" to "R$ 20,00"), texts)
    }

    @Test
    fun `CA-31 name field is an AutoCompleteTextView with threshold 1`() {
        val screen = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()
        val field = screen.findViewById<View>(R.id.etName)

        assertTrue(field is AutoCompleteTextView)
        assertEquals(1, (field as AutoCompleteTextView).threshold)
    }

    @Test
    fun `CA-32 Portuguese default and English strings have the same keys`() {
        fun keys(path: String): Set<String> {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
            val nodes = doc.getElementsByTagName("string")
            return (0 until nodes.length).map { nodes.item(it).attributes.getNamedItem("name").nodeValue }.toSet()
        }
        val pt = keys("src/main/res/values/strings.xml")
        val en = keys("src/main/res/values-en/strings.xml")

        assertTrue(pt.isNotEmpty())
        assertEquals(pt, en)
        val ptBr = android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale("pt", "BR")) }
        val enUs = android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.US) }
        assertEquals("Ratear Conta", app.createConfigurationContext(ptBr).getString(R.string.menu_split))
        assertEquals("Split the Bill", app.createConfigurationContext(enUs).getString(R.string.menu_split))
    }

    @Test
    fun `CA-38 opening a screen from the menu uses the FORWARD pair`() {
        val menu = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        menu.findViewById<View>(R.id.btnRegisterPeople).performClick()
        val intent = shadowOf(menu).nextStartedActivity

        val opened = Robolectric.buildActivity(RegisterPersonActivity::class.java, intent).setup().get()
        val open = checkNotNull(shadowOf(opened).getOverriddenActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN)) { "no OPEN transition declared" }

        assertEquals(TransitionSpec.of(NavDirection.FORWARD), open.enterAnim to open.exitAnim)
    }

    @Test
    fun `CA-39 going back finishes the screen with the BACK pair`() {
        val screen = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup().get()

        screen.onBackPressedDispatcher.onBackPressed()

        assertTrue(screen.isFinishing)
        val close = checkNotNull(shadowOf(screen).getOverriddenActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE)) { "no CLOSE transition declared" }
        assertEquals(TransitionSpec.of(NavDirection.BACK), close.enterAnim to close.exitAnim)

        val viaArrow = Robolectric.buildActivity(SplitActivity::class.java).setup().get()
        viaArrow.findViewById<View>(R.id.btnBack).performClick()
        assertTrue(viaArrow.isFinishing)
    }

    private fun settleAnimations() = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))

    private fun shardsOf(activity: Activity) = activity.findViewById<View>(R.id.shards)

    @Test
    fun `CA-43 back shards play only when returning from a screen this one opened`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val menu = controller.get()
        settleAnimations()
        assertEquals(View.INVISIBLE, shardsOf(menu).visibility)

        // (a) Home and back: not a navigation.
        controller.pause().stop().restart().start().resume()
        assertEquals(View.INVISIBLE, shardsOf(menu).visibility)

        // (b) Open a screen and come back.
        menu.findViewById<View>(R.id.btnRegisterPeople).performClick()
        controller.pause().stop().restart().start().resume()
        assertEquals(View.VISIBLE, shardsOf(menu).visibility)
        settleAnimations()

        // (c) Open a screen, the menu is recreated meanwhile (process death), then come back.
        menu.findViewById<View>(R.id.btnRegisterPeople).performClick()
        controller.pause().stop()
        val saved = android.os.Bundle().also { controller.saveInstanceState(it) }
        controller.destroy()
        // The system rebuilds the menu from its saved state only when the user comes back to it.
        val recreated = Robolectric.buildActivity(MainActivity::class.java).create(saved).start().postCreate(saved).resume().get()
        assertEquals(View.VISIBLE, shardsOf(recreated).visibility)
    }

    @Test
    fun `CA-45 suggestion adapter never filters the ViewModel's results away`() {
        val adapter = PassThroughAdapter(app)
        adapter.replaceAll(listOf("Maria da Silva", "Pedro Lima"))
        var shown = -1

        adapter.filter.filter("ma") { count -> shown = count }
        shadowOf(Looper.getMainLooper()).idle()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        Thread.sleep(200)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(2, shown)
    }

    @Test
    fun `CA-46 chosen payer survives an Activity recreation`() {
        val c = app.container
        runBlocking {
            c.registerPerson()("Maria da Silva")
            c.registerPerson()("Jose Pereira")
            c.registerPerson()("Pedro Lima")
        }
        val controller = Robolectric.buildActivity(AddExpenseActivity::class.java).setup()
        idle()
        val payer = controller.get().findViewById<Spinner>(R.id.spPayer)
        payer.setSelection(1)
        idle()
        assertEquals(1, payer.selectedItemPosition)

        val saved = android.os.Bundle().also { controller.pause().stop(); controller.saveInstanceState(it) }
        controller.destroy()
        val recreated = Robolectric.buildActivity(AddExpenseActivity::class.java).setup(saved).get()
        idle()

        assertEquals("Jose Pereira", recreated.findViewById<Spinner>(R.id.spPayer).selectedItem)
    }

    @Test
    fun `AM-08 amount field takes only digits and shows them masked with the cursor at the end`() {
        val screen = Robolectric.buildActivity(AddExpenseActivity::class.java).setup().get()
        val amount = screen.findViewById<android.widget.EditText>(R.id.etAmount)
        assertEquals(android.text.InputType.TYPE_CLASS_NUMBER, amount.inputType)

        amount.setText("0450"); idle()

        assertEquals("4,50", amount.text.toString())
        assertEquals(amount.text.length, amount.selectionStart)
    }
}
