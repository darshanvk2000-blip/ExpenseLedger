package com.graduation.expenseledger.ui.chart

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.graduation.expenseledger.R
import com.graduation.expenseledger.util.AmountFormatter
import com.graduation.expenseledger.util.ThemeManager
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Minimal custom Canvas Pie Chart with smooth sweep animation showing slice proportions.
 */
class PieChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var expensePercent: Double = 0.0
    private var revenuePercent: Double = 0.0
    private var hasData: Boolean = false
    private var animationProgress: Float = 1f
    private var sweepAnimator: ValueAnimator? = null

    private val rectF = RectF()

    private val expensePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.expense_accent)
    }

    private val revenuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.revenue_accent)
    }

    private val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ThemeManager.resolveColor(context, R.attr.appChartEmpty)
    }

    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(2.5f)
        color = ThemeManager.resolveColor(context, R.attr.appCardBackground)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = spToPx(13f)
        isFakeBoldText = true
    }

    private val emptyLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.resolveColor(context, R.attr.appTextSecondary)
        textAlign = Paint.Align.CENTER
        textSize = spToPx(14f)
        isFakeBoldText = true
    }

    fun setSliceColors(firstSliceColor: Int, secondSliceColor: Int) {
        expensePaint.color = firstSliceColor
        revenuePaint.color = secondSliceColor
        invalidate()
    }

    fun setData(expensePercent: Double, revenuePercent: Double, hasData: Boolean) {
        this.expensePercent = expensePercent.coerceIn(0.0, 100.0)
        this.revenuePercent = revenuePercent.coerceIn(0.0, 100.0)
        this.hasData = hasData

        sweepAnimator?.cancel()
        if (!hasData) {
            animationProgress = 1f
            invalidate()
            return
        }

        sweepAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                animationProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        sweepAnimator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val size = min(width - paddingLeft - paddingRight, height - paddingTop - paddingBottom)
        if (size <= 0) return

        val inset = dpToPx(6f)
        val left = (width - size) / 2f + inset
        val top = (height - size) / 2f + inset
        val right = left + size - inset * 2
        val bottom = top + size - inset * 2
        rectF.set(left, top, right, bottom)

        val centerX = rectF.centerX()
        val centerY = rectF.centerY()
        val radius = rectF.width() / 2f

        if (!hasData) {
            canvas.drawOval(rectF, emptyPaint)
            val baselineY = centerY - (emptyLabelPaint.descent() + emptyLabelPaint.ascent()) / 2f
            canvas.drawText("No Data", centerX, baselineY, emptyLabelPaint)
            return
        }

        val fullExpenseSweep = (expensePercent / 100.0 * 360.0).toFloat()
        val fullRevenueSweep = (360f - fullExpenseSweep).coerceAtLeast(0f)
        val totalAnimatedSweep = 360f * animationProgress
        val drawnExpenseSweep = min(fullExpenseSweep, totalAnimatedSweep)
        val drawnRevenueSweep = (totalAnimatedSweep - fullExpenseSweep).coerceIn(0f, fullRevenueSweep)

        val startAngle = -90f

        if (drawnExpenseSweep > 0f) {
            canvas.drawArc(rectF, startAngle, drawnExpenseSweep, true, expensePaint)
        }
        if (drawnRevenueSweep > 0f) {
            canvas.drawArc(rectF, startAngle + fullExpenseSweep, drawnRevenueSweep, true, revenuePaint)
        }

        if (fullExpenseSweep > 0f && fullRevenueSweep > 0f && animationProgress > 0.95f) {
            drawRadiusLine(canvas, centerX, centerY, radius, startAngle)
            drawRadiusLine(canvas, centerX, centerY, radius, startAngle + fullExpenseSweep)
        }

        // Smoothly fade percentage labels in as the sweep completes
        if (animationProgress >= 0.72f) {
            val labelAlpha = (((animationProgress - 0.72f) / 0.28f).coerceIn(0f, 1f) * 255).toInt()
            labelPaint.alpha = labelAlpha

            if (expensePercent >= 99.9) {
                drawCenteredText(canvas, AmountFormatter.formatPercentage(expensePercent), centerX, centerY)
            } else if (revenuePercent >= 99.9) {
                drawCenteredText(canvas, AmountFormatter.formatPercentage(revenuePercent), centerX, centerY)
            } else {
                if (expensePercent >= 10.0) {
                    drawSliceLabel(
                        canvas,
                        AmountFormatter.formatPercentage(expensePercent),
                        centerX,
                        centerY,
                        radius * 0.58f,
                        startAngle + fullExpenseSweep / 2f
                    )
                }
                if (revenuePercent >= 10.0) {
                    drawSliceLabel(
                        canvas,
                        AmountFormatter.formatPercentage(revenuePercent),
                        centerX,
                        centerY,
                        radius * 0.58f,
                        startAngle + fullExpenseSweep + fullRevenueSweep / 2f
                    )
                }
            }
        }
    }

    private fun drawRadiusLine(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        angleDegrees: Float
    ) {
        val rad = Math.toRadians(angleDegrees.toDouble())
        val endX = cx + (radius * cos(rad)).toFloat()
        val endY = cy + (radius * sin(rad)).toFloat()
        canvas.drawLine(cx, cy, endX, endY, dividerPaint)
    }

    private fun drawSliceLabel(
        canvas: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        distance: Float,
        midAngleDegrees: Float
    ) {
        val rad = Math.toRadians(midAngleDegrees.toDouble())
        val x = cx + (distance * cos(rad)).toFloat()
        val y = cy + (distance * sin(rad)).toFloat()
        drawCenteredText(canvas, text, x, y)
    }

    private fun drawCenteredText(canvas: Canvas, text: String, x: Float, y: Float) {
        val baseline = y - (labelPaint.descent() + labelPaint.ascent()) / 2f
        canvas.drawText(text, x, baseline, labelPaint)
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
}
