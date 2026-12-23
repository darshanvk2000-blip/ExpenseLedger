package com.graduation.expenseledger.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.model.MonthlyCashflow
import com.graduation.expenseledger.util.ThemeManager
import java.util.Locale

/**
 * Minimal 6-month grouped Cashflow bar chart comparing monthly Revenue (green)
 * vs Expenses (red), highlighting deficit/overspending months so the user can
 * immediately see when spending exceeded income.
 */
class CashflowChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var months: List<MonthlyCashflow> = emptyList()
    private var currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL
    private var animProgress: Float = 1f
    private var barAnimator: android.animation.ValueAnimator? = null

    private val barRect = RectF()
    private val highlightRect = RectF()

    private val revenueBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.revenue_accent)
    }

    private val expenseBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.expense_accent)
    }

    private val deficitHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ThemeManager.resolveColor(context, R.attr.appExpenseTint)
    }

    private val baselinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1f)
        color = ThemeManager.resolveColor(context, R.attr.appCardStroke)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.resolveColor(context, R.attr.appTextSecondary)
        textSize = spToPx(11f)
        textAlign = Paint.Align.CENTER
    }

    private val deficitLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.expense_accent)
        textSize = spToPx(11f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val scalePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.resolveColor(context, R.attr.appTextSecondary)
        textSize = spToPx(10f)
        textAlign = Paint.Align.RIGHT
    }

    fun setData(monthlyCashflow: List<MonthlyCashflow>, currency: String) {
        months = monthlyCashflow
        currencySymbol = currency

        barAnimator?.cancel()
        val hasAny = monthlyCashflow.any {
            it.expenses.signum() > 0 || it.revenue.signum() > 0
        }
        if (!hasAny) {
            animProgress = 1f
            invalidate()
            return
        }

        barAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 540L
            interpolator = android.view.animation.DecelerateInterpolator()
            addUpdateListener { anim ->
                animProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        barAnimator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (months.isEmpty()) return

        val padLeft = dpToPx(46f)
        val padRight = dpToPx(10f)
        val padTop = dpToPx(16f)
        val padBottom = dpToPx(28f)

        val chartLeft = padLeft
        val chartRight = width - padRight
        val chartTop = padTop
        val chartBottom = height - padBottom
        val chartW = (chartRight - chartLeft).coerceAtLeast(1f)
        val chartH = (chartBottom - chartTop).coerceAtLeast(1f)

        val maxVal = months.maxOfOrNull { maxOf(it.expenses.toDouble(), it.revenue.toDouble()) } ?: 0.0
        val scaleMax = if (maxVal > 0.0) maxVal * 1.15 else 1.0

        // Horizontal reference lines (top, mid, baseline)
        val midY = chartTop + chartH / 2f
        canvas.drawLine(chartLeft, chartTop, chartRight, chartTop, baselinePaint)
        canvas.drawLine(chartLeft, midY, chartRight, midY, baselinePaint)
        canvas.drawLine(chartLeft, chartBottom, chartRight, chartBottom, baselinePaint)

        // Compact Y scale ticks
        val offset = dpToPx(3f)
        if (maxVal > 0.0) {
            canvas.drawText(formatCompact(scaleMax, currencySymbol), chartLeft - dpToPx(6f), chartTop + offset, scalePaint)
            canvas.drawText(formatCompact(scaleMax / 2.0, currencySymbol), chartLeft - dpToPx(6f), midY + offset, scalePaint)
        }
        canvas.drawText("${currencySymbol}0", chartLeft - dpToPx(6f), chartBottom + offset, scalePaint)

        val groupWidth = chartW / months.size
        val barWidth = (groupWidth * 0.28f).coerceIn(dpToPx(6f), dpToPx(18f))
        val barGap = dpToPx(3f)
        val corner = dpToPx(4f)

        months.forEachIndexed { index, month ->
            val groupLeft = chartLeft + index * groupWidth
            val centerX = groupLeft + groupWidth / 2f

            // Highlight overspending months so user immediately spots what went wrong
            if (month.isOverspent) {
                highlightRect.set(
                    groupLeft + dpToPx(3f),
                    chartTop - dpToPx(4f),
                    groupLeft + groupWidth - dpToPx(3f),
                    chartBottom
                )
                canvas.drawRoundRect(highlightRect, dpToPx(6f), dpToPx(6f), deficitHighlightPaint)
            }

            // Revenue bar (left of center, rises smoothly)
            val revRatio = (month.revenue.toDouble() / scaleMax).toFloat().coerceIn(0f, 1f) * animProgress
            if (revRatio > 0f) {
                val revTop = (chartBottom - revRatio * chartH).coerceAtMost(chartBottom - dpToPx(3f))
                barRect.set(centerX - barGap / 2f - barWidth, revTop, centerX - barGap / 2f, chartBottom)
                canvas.drawRoundRect(barRect, corner, corner, revenueBarPaint)
            }

            // Expense bar (right of center, rises smoothly)
            val expRatio = (month.expenses.toDouble() / scaleMax).toFloat().coerceIn(0f, 1f) * animProgress
            if (expRatio > 0f) {
                val expTop = (chartBottom - expRatio * chartH).coerceAtMost(chartBottom - dpToPx(3f))
                barRect.set(centerX + barGap / 2f, expTop, centerX + barGap / 2f + barWidth, chartBottom)
                canvas.drawRoundRect(barRect, corner, corner, expenseBarPaint)

                // Crisp warning dot above overspent expense bar
                if (month.isOverspent && animProgress > 0.85f) {
                    canvas.drawCircle(
                        centerX + barGap / 2f + barWidth / 2f,
                        (expTop - dpToPx(6f)).coerceAtLeast(dpToPx(4f)),
                        dpToPx(3f),
                        expenseBarPaint
                    )
                }
            }

            // Month label (red bold if overspent)
            val monthPaint = if (month.isOverspent) deficitLabelPaint else labelPaint
            canvas.drawText(month.shortLabel, centerX, chartBottom + dpToPx(16f), monthPaint)
        }
    }

    private fun dpToPx(dp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    private fun spToPx(sp: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)

    companion object {
        fun formatCompact(value: Double, currencySymbol: String): String {
            val absVal = kotlin.math.abs(value)
            val scaled = when {
                absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
                absVal >= 1_000_000.0 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
                absVal >= 1_000.0 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
                else -> String.format(Locale.US, "%.0f", value)
            }
            return "$currencySymbol$scaled"
        }
    }
}
