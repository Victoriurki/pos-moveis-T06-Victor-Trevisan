package br.com.trevisansystems.billsplit.ui.motion

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import br.com.trevisansystems.billsplit.R

/**
 * Three faceted planes (ocre, slate, terracotta) that sweep across the screen in the navigation
 * direction: right-to-left when going FORWARD, left-to-right when going BACK. Decorative only.
 */
class CubistShardsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val fills = listOf(R.color.ocre_acao, R.color.ardosia, R.color.terracota).map { color ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = ContextCompat.getColor(context, color); style = Paint.Style.FILL }
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.tinta)
        style = Paint.Style.STROKE
        strokeWidth = resources.getDimension(R.dimen.border)
        strokeJoin = Paint.Join.MITER
    }
    private val path = Path()
    private val shardMs = resources.getInteger(R.integer.motion_shard_ms).toLong()
    private val staggerMs = resources.getInteger(R.integer.motion_shard_stagger_ms).toLong()
    private var direction = NavDirection.FORWARD
    private var elapsedMs = -1L
    private var animator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        visibility = INVISIBLE
    }

    fun play(direction: NavDirection) {
        if (!Motion.enabled(context)) return
        this.direction = direction
        animator?.cancel()
        val total = shardMs + staggerMs * (fills.size - 1)
        visibility = VISIBLE
        animator = ValueAnimator.ofFloat(0f, total.toFloat()).apply {
            duration = total
            interpolator = LinearInterpolator()
            addUpdateListener { elapsedMs = (it.animatedValue as Float).toLong(); invalidate() }
            doOnEnd()
            start()
        }
    }

    private fun ValueAnimator.doOnEnd() = addListener(object : android.animation.AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: android.animation.Animator) {
            elapsedMs = -1L
            visibility = INVISIBLE
        }
    })

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (elapsedMs < 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val shardWidth = w * 0.55f
        fills.forEachIndexed { index, paint ->
            val local = (elapsedMs - index * staggerMs).coerceIn(0, shardMs).toFloat() / shardMs
            if (local <= 0f || local >= 1f) return@forEachIndexed
            // Each plane travels from one edge to past the other; BACK mirrors FORWARD.
            val travel = w + shardWidth
            val x = if (direction == NavDirection.FORWARD) w - local * travel else -shardWidth + local * travel
            val top = h * (0.12f + 0.26f * index)
            val bottom = top + h * 0.34f
            path.reset()
            path.moveTo(x + shardWidth * 0.30f, top)
            path.lineTo(x + shardWidth, top + h * 0.05f)
            path.lineTo(x + shardWidth * 0.75f, bottom)
            path.lineTo(x, bottom - h * 0.08f)
            path.close()
            canvas.drawPath(path, paint)
            canvas.drawPath(path, outline)
        }
    }
}
