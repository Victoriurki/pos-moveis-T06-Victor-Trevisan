package br.com.trevisansystems.billsplit.ui

import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.ui.expense.AddExpenseActivity
import br.com.trevisansystems.billsplit.ui.history.HistoryActivity
import br.com.trevisansystems.billsplit.ui.menu.MainActivity
import br.com.trevisansystems.billsplit.ui.people.RegisterPersonActivity
import br.com.trevisansystems.billsplit.ui.settings.SettingsActivity
import br.com.trevisansystems.billsplit.ui.split.SplitActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SDD portrait-only: PO-01 */
@RunWith(RobolectricTestRunner::class)
class PortraitOnlyTest {

    @Test
    fun `PO-01 every screen is locked to portrait`() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf(
            MainActivity::class.java, RegisterPersonActivity::class.java, AddExpenseActivity::class.java,
            SplitActivity::class.java, HistoryActivity::class.java, SettingsActivity::class.java,
        ).forEach { screen ->
            val info = app.packageManager.getActivityInfo(ComponentName(app, screen), 0)
            assertEquals(screen.simpleName, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
        }
    }
}
