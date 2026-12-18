package br.com.trevisansystems.billsplit.ui.motion

import android.animation.ValueAnimator
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.View
import android.view.animation.AnimationUtils
import br.com.trevisansystems.billsplit.R

/** Accessibility guard: no decorative motion when the system animation scale is 0. */
object Motion {

    fun enabled(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ValueAnimator.areAnimatorsEnabled()
        } else {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        }

    /** Three dry horizontal knocks on a field that failed validation. */
    fun shake(view: View) {
        if (enabled(view.context)) view.startAnimation(AnimationUtils.loadAnimation(view.context, R.anim.shake))
    }
}
