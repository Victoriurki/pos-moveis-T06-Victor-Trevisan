package br.com.trevisansystems.billsplit.ui.motion

import android.app.Activity
import android.content.Intent
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import br.com.trevisansystems.billsplit.BillSplitApp
import br.com.trevisansystems.billsplit.R
import br.com.trevisansystems.billsplit.di.AppContainer
import br.com.trevisansystems.billsplit.ui.ClickGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Base screen. Every navigation declares its direction: opening a screen is FORWARD, leaving it
 * (system back, gesture, header arrow) is BACK, and each direction gets its mirrored transition
 * plus a cubist shard sweep in the same direction.
 *
 * Language changes do not recreate the screen (that showed a black frame): the manifest declares
 * `locale|layoutDirection` and the content is rendered again in the same window (SDD seamless-language).
 */
abstract class MotionActivity : AppCompatActivity() {

    protected val container: AppContainer get() = (application as BillSplitApp).container

    /** The menu is the root: system back leaves the app normally. */
    protected open val isRoot: Boolean = false

    /**
     * True after this screen opened another one. Only then is coming back a BACK navigation;
     * returning from Home, recents or the lock screen is not navigation and does not animate.
     */
    private var awaitingReturn = false

    /** One tap at a time for every protected control of this screen (SDD input-safety). */
    private val clickGuard by lazy { ClickGuard(resources.getInteger(R.integer.click_guard_ms).toLong()) }

    /** Click listener that ignores a second tap (on this or any other protected control) inside the window. */
    protected fun View.onSafeClick(block: () -> Unit) {
        setOnClickListener { if (clickGuard.accept()) block() }
    }

    /** Runs [block] only if the screen's guard accepts it: for actions that are not view clicks (keyboard Done). */
    protected fun guarded(block: () -> Unit) {
        if (clickGuard.accept()) block()
    }

    /** Collectors of the current rendering; cancelled when the screen is rendered again. */
    private val screenJobs = mutableListOf<Job>()

    /** Language and direction the content was last rendered with. */
    private var renderedFor: String? = null

    private fun configKey(): String = resources.configuration.let { "${it.locales.toLanguageTags()}|${it.layoutDirection}" }

    /** Inflates the content, wires listeners and starts collectors with [observeWhileStarted]. Runs again on a language change. */
    protected abstract fun renderScreen()

    /** Collects while STARTED, tied to the current rendering. */
    protected fun observeWhileStarted(block: suspend CoroutineScope.() -> Unit) {
        screenJobs += lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED, block) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        awaitingReturn = savedInstanceState?.getBoolean(KEY_AWAITING_RETURN) ?: false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val (openEnter, openExit) = TransitionSpec.of(NavDirection.FORWARD)
            val (closeEnter, closeExit) = TransitionSpec.of(NavDirection.BACK)
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, openEnter, openExit)
            overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, closeEnter, closeExit)
        }
        if (!isRoot) onBackPressedDispatcher.addCallback(this) { navigateBack() }
        render()
    }

    /** Language changes arrive here (manifest): same window, new strings, no entry animation. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        renderIfLanguageChanged()
    }

    /** Below API 33 AppCompat may switch the resources without a callback (e.g. during onCreate). */
    override fun onStart() {
        super.onStart()
        renderIfLanguageChanged()
    }

    /** A touch outside the focused text field hides the keyboard; the touch still reaches its target. */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val field = window.decorView.findFocus()
            if (field is EditText && !field.contains(event.rawX, event.rawY)) dismissKeyboard(field)
        }
        return super.dispatchTouchEvent(event)
    }

    private fun View.contains(rawX: Float, rawY: Float): Boolean {
        val bounds = Rect()
        return getGlobalVisibleRect(bounds) && bounds.contains(rawX.toInt(), rawY.toInt())
    }

    private fun dismissKeyboard(field: View) {
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(field.windowToken, 0)
        field.clearFocus()
    }

    private fun renderIfLanguageChanged() {
        if (configKey() != renderedFor) render()
    }

    private fun render() {
        screenJobs.forEach { it.cancel() }
        screenJobs.clear()
        renderScreen()
        bindBackButton()
        applySystemBarInsets()
        renderedFor = configKey()
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        if (savedInstanceState == null) playShards(NavDirection.FORWARD)
    }

    /**
     * Coming back from a screen opened on top of this one (also after this one was recreated).
     * Played on resume, when the screen is actually visible again.
     */
    override fun onResume() {
        super.onResume()
        if (awaitingReturn) {
            awaitingReturn = false
            playShards(NavDirection.BACK)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AWAITING_RETURN, awaitingReturn)
    }

    protected fun navigateForward(screen: Class<out Activity>) {
        awaitingReturn = true
        startActivity(Intent(this, screen))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val (enter, exit) = TransitionSpec.of(NavDirection.FORWARD)
            @Suppress("DEPRECATION")
            overridePendingTransition(enter, exit)
        }
    }

    protected fun navigateBack() {
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val (enter, exit) = TransitionSpec.of(NavDirection.BACK)
            @Suppress("DEPRECATION")
            overridePendingTransition(enter, exit)
        }
    }

    /** Wires the header arrow, if the screen has one, to BACK. */
    private fun bindBackButton() {
        findViewById<View>(R.id.btnBack)?.onSafeClick { navigateBack() }
    }

    private fun playShards(direction: NavDirection) {
        findViewById<CubistShardsView>(R.id.shards)?.play(direction)
    }

    private companion object {
        const val KEY_AWAITING_RETURN = "awaitingReturn"
    }

    /** targetSdk 36 is edge-to-edge: keep content clear of the status and navigation bars. */
    private fun applySystemBarInsets() {
        val root = findViewById<View>(R.id.screenRoot) ?: return
        // Takes the focus a dismissed field gives up, instead of handing it to the first field again.
        root.isFocusableInTouchMode = true
        // Cream background behind transparent bars: system icons must be dark to stay legible.
        WindowCompat.getInsetsController(window, root).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(root)
    }
}
