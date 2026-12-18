package br.com.trevisansystems.billsplit.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import br.com.trevisansystems.billsplit.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** SDD xiaomi-display: XR-01, XR-02 */
@RunWith(RobolectricTestRunner::class)
class XiaomiDisplayTest {

    private val app get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun forceDarkAllowed(theme: Int): Boolean {
        val array = ContextThemeWrapper(app, theme).obtainStyledAttributes(intArrayOf(android.R.attr.forceDarkAllowed))
        return array.getBoolean(0, true).also { array.recycle() }
    }

    @Test
    fun `XR-01 screens and dialogs opt out of forced dark mode`() {
        assertFalse("screens", forceDarkAllowed(R.style.Theme_BillSplit))
        val dialogTheme = ContextThemeWrapper(app, R.style.Theme_BillSplit).obtainStyledAttributes(intArrayOf(android.R.attr.dialogTheme))
            .let { it.getResourceId(0, 0).also { _ -> it.recycle() } }
        assertTrue("a dialog theme is set", dialogTheme != 0)
        assertFalse("dialogs", forceDarkAllowed(dialogTheme))
    }

    @Test
    fun `XR-02 nothing with text has a fixed height, so a large system font never clips it`() {
        val layouts = R.layout::class.java.fields.filter { it.name.startsWith("activity_") || it.name.startsWith("dialog_") || it.name.startsWith("item_") }
        assertTrue(layouts.size >= 10)
        val context = ContextThemeWrapper(app, R.style.Theme_BillSplit)
        val problems = mutableListOf<String>()
        layouts.forEach { field ->
            val root = LayoutInflater.from(context).inflate(field.getInt(null), FrameLayout(context), false)
            fun walk(view: View) {
                if (view is TextView) {
                    var current: View? = view
                    while (current != null && current !== root.parent) {
                        val height = current.layoutParams?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT
                        if (height > 0) {
                            problems += "${field.name}: ${app.resources.getResourceEntryNameOrNull(current.id) ?: current.javaClass.simpleName} height=${height}px"
                        }
                        current = current.parent as? View
                    }
                }
                if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
            }
            walk(root)
        }
        assertEquals("fixed heights around text:\n" + problems.distinct().joinToString("\n"), emptyList<String>(), problems.distinct())
    }

    private fun android.content.res.Resources.getResourceEntryNameOrNull(id: Int): String? =
        if (id == View.NO_ID) null else runCatching { getResourceEntryName(id) }.getOrNull()
}
