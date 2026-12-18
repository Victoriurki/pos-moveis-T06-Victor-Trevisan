package br.com.trevisansystems.billsplit.ui.motion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import br.com.trevisansystems.billsplit.R

/** Static faceted planes behind each screen; [facetVariant] picks the composition of the prototype. */
class CubistBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val variant: Int
    private val ocre = paint(R.color.ochre_action)
    private val slate = paint(R.color.slate)
    private val terracotta = paint(R.color.terracotta)
    private val path = Path()

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.CubistBackdropView)
        variant = a.getInt(R.styleable.CubistBackdropView_facetVariant, 0)
        a.recycle()
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = ContextCompat.getColor(context, color) }

    /** Points are fractions of the view size: x0, y0, x1, y1, ... */
    private fun Canvas.facet(paint: Paint, vararg p: Float) {
        path.reset()
        path.moveTo(p[0] * width, p[1] * height)
        var i = 2
        while (i < p.size) { path.lineTo(p[i] * width, p[i + 1] * height); i += 2 }
        path.close()
        drawPath(path, paint)
    }

    override fun onDraw(canvas: Canvas) {
        when (variant) {
            0 -> { // menu: stacked planes top-right
                canvas.facet(slate, 0.55f, 0f, 1f, 0f, 1f, 0.28f, 0.39f, 0.40f)
                canvas.facet(ocre, 0.50f, 0.19f, 0.94f, 0.15f, 0.80f, 0.42f, 0.53f, 0.38f)
                canvas.facet(terracotta, 0.78f, 0.28f, 1f, 0.33f, 1f, 0.45f, 0.67f, 0.41f)
            }
            1 -> { // people: ground planes bottom
                canvas.facet(slate, 0f, 0.82f, 0.60f, 0.71f, 1f, 0.84f, 1f, 1f, 0f, 1f)
                canvas.facet(terracotta, 0.48f, 0.87f, 1f, 0.80f, 1f, 1f, 0.42f, 1f)
            }
            2 -> { // expense: single terracotta plane right
                canvas.facet(terracotta, 0.71f, 0.09f, 1f, 0.12f, 1f, 0.31f, 0.58f, 0.26f)
            }
            else -> { // split and settings: thin ochre sliver
                canvas.facet(ocre, 0.86f, 0.62f, 1f, 0.58f, 1f, 0.78f, 0.80f, 0.76f)
            }
        }
    }
}
