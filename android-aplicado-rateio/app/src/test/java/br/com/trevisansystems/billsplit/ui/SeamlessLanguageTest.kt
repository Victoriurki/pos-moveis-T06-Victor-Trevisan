package br.com.trevisansystems.billsplit.ui

import android.app.Activity
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.AutoCompleteTextView
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.menu.MainActivity
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import br.com.trevisansystems.billsplit.ui.settings.SettingsActivity
import br.com.trevisansystems.billsplit.ui.split.SplitActivity
import java.time.Duration
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/** SDD seamless-language: LC-01..LC-07 (LC-08 is measured on the device). */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR")
class SeamlessLanguageTest {

    private val app get() = ApplicationProvider.getApplicationContext<BillSplitApp>()

    @Before fun setUp() {
        app.container.io = Dispatchers.Unconfined
    }

    @After fun tearDown() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    private fun rowsOf(list: RecyclerView): List<String> = (0 until list.childCount).map { i ->
        val row = list.getChildAt(i)
        row.findViewById<TextView>(R.id.tvName).text.toString() + "=" + row.findViewById<TextView>(R.id.tvAmount).text.toString()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    private fun en(id: Int): String {
        val config = Configuration(app.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        return app.createConfigurationContext(config).getString(id)
    }

    private fun pt(id: Int): String {
        val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag("pt-BR")) }
        return app.createConfigurationContext(config).getString(id)
    }

    private fun texts(activity: Activity): List<String> {
        val out = mutableListOf<String>()
        fun walk(view: View) {
            if (view is TextView && view.visibility == View.VISIBLE) out += view.text.toString()
            if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    /** Applies an English configuration the way the system does after setApplicationLocales. */
    private fun <T : Activity> ActivityController<T>.switchToEnglish(): T {
        val before = get()
        val config = Configuration(before.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        configurationChange(config)
        idle()
        assertSame("the screen must not be recreated", before, get())
        assertFalse(get().isDestroyed)
        return get()
    }

    @Test
    fun `LC-01 every screen handles locale changes but not rotation`() {
        val screens = listOf(MainActivity::class.java, RegisterPersonActivity::class.java, AddExpenseActivity::class.java,
            SplitActivity::class.java, SettingsActivity::class.java, br.com.trevisansystems.billsplit.ui.history.HistoryActivity::class.java)
        screens.forEach { screen ->
            val flags = app.packageManager.getActivityInfo(ComponentName(app, screen), 0).configChanges
            assertTrue("$screen locale", flags and ActivityInfo.CONFIG_LOCALE != 0)
            assertTrue("$screen layoutDirection", flags and ActivityInfo.CONFIG_LAYOUT_DIRECTION != 0)
            assertEquals("$screen orientation", 0, flags and ActivityInfo.CONFIG_ORIENTATION)
            assertEquals("$screen screenSize", 0, flags and ActivityInfo.CONFIG_SCREEN_SIZE)
        }
    }

    @Test
    fun `LC-02 settings switches language in place`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        idle()
        assertTrue(texts(controller.get()).contains(pt(R.string.settings_title)))

        val screen = controller.switchToEnglish()

        val shown = texts(screen)
        assertTrue(shown.contains(en(R.string.settings_title)))
        assertFalse(shown.contains(pt(R.string.settings_title)))
    }

    @Test
    fun `LC-03 expense form keeps its state when the language changes`() {
        val controller = Robolectric.buildActivity(AddExpenseActivity::class.java).setup()
        idle()
        controller.get().findViewById<View>(R.id.btnAdd).performClick()  // empty amount -> error event
        settle()
        assertEquals(View.VISIBLE, controller.get().findViewById<TextView>(R.id.tvFeedback).visibility)
        controller.get().findViewById<EditText>(R.id.etAmount).setText("450")
        controller.get().findViewById<CheckBox>(R.id.cbShared).performClick()
        idle()

        val screen = controller.switchToEnglish()

        assertEquals("4,50", screen.findViewById<EditText>(R.id.etAmount).text.toString())
        assertTrue(screen.findViewById<CheckBox>(R.id.cbShared).isChecked)
        assertFalse(screen.findViewById<Spinner>(R.id.spPayer).isEnabled)
        assertTrue(texts(screen).contains(en(R.string.expense_amount_label)))
        assertFalse(texts(screen).contains(pt(R.string.expense_amount_label)))
        val feedback = screen.findViewById<TextView>(R.id.tvFeedback)
        assertTrue("one-shot error must not be replayed", feedback.visibility != View.VISIBLE || feedback.text.isEmpty())
    }

    @Test
    fun `LC-04 split keeps its rows and does not replay the cascade`() {
        val c = app.container
        runBlocking {
            c.registerPerson()("Maria"); c.registerPerson()("Jose"); c.registerPerson()("Pedro")
            c.addExpense()("45,00", true, null)
        }
        val controller = Robolectric.buildActivity(SplitActivity::class.java).setup()
        idle()
        val before = controller.get().findViewById<TextView>(R.id.tvTotal).text.toString()
        assertNotNull("first Ready schedules the cascade", controller.get().findViewById<RecyclerView>(R.id.rvShares).layoutAnimation)
        settle()
        val rowsBefore = rowsOf(controller.get().findViewById(R.id.rvShares))
        assertEquals(3, rowsBefore.size)

        val screen = controller.switchToEnglish()

        val rows = screen.findViewById<RecyclerView>(R.id.rvShares)
        assertEquals(3, rows.adapter?.itemCount)
        assertEquals(before, screen.findViewById<TextView>(R.id.tvTotal).text.toString())
        assertTrue(texts(screen).contains(en(R.string.split_total_label)))
        assertFalse(texts(screen).contains(pt(R.string.split_total_label)))
        assertNull("re-render must not schedule the cascade", rows.layoutAnimation)
        settle()
        assertEquals(rowsBefore, rowsOf(rows))

        // Coming back to the screen loads a new Ready: that one animates again.
        controller.pause().stop().restart().start().resume()
        idle()
        assertNotNull(screen.findViewById<RecyclerView>(R.id.rvShares).layoutAnimation)
    }

    @Test
    fun `LC-05 typed name survives the language change`() {
        val controller = Robolectric.buildActivity(RegisterPersonActivity::class.java).setup()
        idle()
        controller.get().findViewById<AutoCompleteTextView>(R.id.etName).setText("Ma")
        idle()

        val screen = controller.switchToEnglish()

        assertEquals("Ma", screen.findViewById<AutoCompleteTextView>(R.id.etName).text.toString())
        assertTrue(texts(screen).contains(en(R.string.register_button)))
        assertFalse(texts(screen).contains(pt(R.string.register_button)))
    }

    @Test
    fun `LC-06 menu switches in place and keeps navigating forward`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()

        val menu = controller.switchToEnglish()

        assertTrue(texts(menu).contains(en(R.string.menu_settings)))
        assertFalse(texts(menu).contains(pt(R.string.menu_settings)))
        menu.findViewById<View>(R.id.btnSettings).performClick()
        assertEquals(SettingsActivity::class.java.name, shadowOf(menu).nextStartedActivity.component?.className)
    }

    @Test
    fun `LC-07 re-rendering does not fire the shards`() {
        listOf(MainActivity::class.java, AddExpenseActivity::class.java).forEach { type ->
            val controller = Robolectric.buildActivity(type).setup()
            settle()
            assertEquals("$type precondition", View.INVISIBLE, controller.get().findViewById<View>(R.id.shards).visibility)

            val screen = controller.switchToEnglish()

            assertEquals("$type", View.INVISIBLE, screen.findViewById<View>(R.id.shards).visibility)
        }
    }

    @Test
    fun `LC-10 language picker stays on English after the in-place re-render`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        idle()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))

        val screen = controller.switchToEnglish()
        idle()

        val picker = screen.findViewById<Spinner>(R.id.spLanguage)
        assertEquals(1, picker.selectedItemPosition)
        assertEquals(en(R.string.settings_language_en), picker.selectedItem)
        assertEquals("en", AppCompatDelegate.getApplicationLocales().toLanguageTags())
    }

    @Test
    fun `LC-11 a stopped menu switches in place and plays the back shards on return`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        settle()
        val menu = controller.get()
        menu.findViewById<View>(R.id.btnSettings).performClick()
        controller.pause().stop()

        val config = Configuration(menu.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        controller.configurationChange(config)
        controller.restart().start().resume()

        // Checked right on resume, like CA-43: Robolectric's idle can run the animator to its end.
        assertEquals(View.VISIBLE, menu.findViewById<View>(R.id.shards).visibility)

        assertSame(menu, controller.get())
        assertTrue(texts(menu).contains(en(R.string.menu_settings)))
    }

    @Test
    fun `LC-12 a locale applied without a callback is rendered when the screen starts again`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        idle()
        val menu = controller.get()
        assertTrue(texts(menu).contains(pt(R.string.menu_settings)))

        // Below API 33 AppCompat updates the resources during onCreate without calling onConfigurationChanged.
        val config = Configuration(menu.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        @Suppress("DEPRECATION")
        menu.resources.updateConfiguration(config, menu.resources.displayMetrics)
        controller.pause().stop().restart().start().resume()
        idle()

        assertSame(menu, controller.get())
        assertTrue(texts(menu).contains(en(R.string.menu_settings)))
    }

    @Test
    fun `LC-13 a configuration callback without a language change does not re-inflate`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        idle()
        val screen = controller.get()
        val root = screen.findViewById<View>(R.id.screenRoot)

        screen.onConfigurationChanged(Configuration(screen.resources.configuration))
        idle()

        assertSame(root, screen.findViewById<View>(R.id.screenRoot))
    }

    @Test
    fun `RL-04 split shows the rate value and a localized quote time`() {
        val c = app.container
        c.settings().setCurrency(br.com.trevisansystems.billsplit.domain.Currency.USD)
        runBlocking { c.registerPerson()("Maria"); c.addExpense()("10.00", true, null) }
        c.settings().setCurrency(br.com.trevisansystems.billsplit.domain.Currency.BRL)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())
        br.com.trevisansystems.billsplit.data.rates.PrefsRateCache(app.getSharedPreferences("exchange_rate", android.content.Context.MODE_PRIVATE))
            .write(br.com.trevisansystems.billsplit.data.rates.CachedRate(
                br.com.trevisansystems.billsplit.domain.ExchangeRate(5_736_100, "2026-12-17 09:05:00"), today))

        val controller = Robolectric.buildActivity(SplitActivity::class.java).setup()
        idle()
        val info = { controller.get().findViewById<TextView>(R.id.tvRateInfo) }
        assertEquals(View.VISIBLE, info().visibility)
        assertEquals("Cotação usada: US$ 1 = R$ 5,7361 · 17/12/2026 09:05", info().text.toString())

        controller.switchToEnglish()
        idle()

        assertEquals("Rate used: US$1 = R$ 5,7361 · Dec 17, 2026 9:05 AM", info().text.toString())
    }
}
