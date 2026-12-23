package com.graduation.expenseledger.ui.chart

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.model.GrowthPoint
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.util.ThemeManager
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.max

/**
 * Custom minimal XY growth graph:
 * - X-axis represents cumulative Total Expenses
 * - Y-axis represents cumulative Total Revenue
 * Continuously grows as expenses and revenue entries are added over time.
 */
class GrowthGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var points: List<GrowthPoint> = emptyList()
    private var currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL

    private val trajectoryPath = Path()

    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1.5f)
        color = ThemeManager.resolveColor(context, R.attr.appTextSecondary)
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1f)
        color = ThemeManager.resolveColor(context, R.attr.appCardStroke)
    }

    private val parityPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1f)
        color = ThemeManager.resolveColor(context, R.attr.appCardStroke)
        pathEffect = DashPathEffect(floatArrayOf(dpToPx(4f), dpToPx(4f)), 0f)
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(2.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = ThemeManager.resolveColor(context, androidx.appcompat.R.attr.colorPrimary)
    }

    private val expenseDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.expense_accent)
    }

    private val revenueDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = ContextCompat.getColor(context, R.color.revenue_accent)
    }

    private val endpointRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(2f)
        color = ThemeManager.resolveColor(context, R.attr.appCardBackground)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.resolveColor(context, R.attr.appTextSecondary)
        textSize = spToPx(10f)
    }

    private val axisTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.resolveColor(context, R.attr.appTextPrimary)
        textSize = spToPx(11f)
        isFakeBoldText = true
    }

    private val emptyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ThemeManager.resolveColor(context, R.attr.appTextSecondary)
        textSize = spToPx(12f)
        textAlign = Paint.Align.CENTER
    }

    fun setData(growthPoints: List<GrowthPoint>, currency: String) {
        points = growthPoints
        currencySymbol = currency
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val padLeft = dpToPx(56f)
        val padRight = dpToPx(18f)
        val padTop = dpToPx(24f)
        val padBottom = dpToPx(44f)

        val chartLeft = padLeft
        val chartRight = width - padRight
        val chartTop = padTop
        val chartBottom = height - padBottom
        val chartW = (chartRight - chartLeft).coerceAtLeast(1f)
        val chartH = (chartBottom - chartTop).coerceAtLeast(1f)

        // Subtle grid lines (50% and 100%)
        val midY = chartTop + chartH / 2f
        val midX = chartLeft + chartW / 2f
        canvas.drawLine(chartLeft, chartTop, chartRight, chartTop, gridPaint)
        canvas.drawLine(chartLeft, midY, chartRight, midY, gridPaint)
        canvas.drawLine(midX, chartTop, midX, chartBottom, gridPaint)
        canvas.drawLine(chartRight, chartTop, chartRight, chartBottom, gridPaint)

        // X and Y axes
        canvas.drawLine(chartLeft, chartTop, chartLeft, chartBottom, axisPaint)
        canvas.drawLine(chartLeft, chartBottom, chartRight, chartBottom, axisPaint)

        // Axis titles
        axisTitlePaint.textAlign = Paint.Align.LEFT
        canvas.drawText("↑ Total Revenue", chartLeft, chartTop - dpToPx(8f), axisTitlePaint)

        axisTitlePaint.textAlign = Paint.Align.CENTER
        canvas.drawText(
            "Total Expenses →",
            chartLeft + chartW / 2f,
            height - dpToPx(6f),
            axisTitlePaint
        )

        if (points.size <= 1) {
            canvas.drawText(
                "Add expenses & revenue to see growth",
                chartLeft + chartW / 2f,
                chartTop + chartH / 2f,
                emptyTextPaint
            )
            return
        }

        val maxExpense = points.maxOf { it.cumulativeExpenses.toDouble() }
        val maxRevenue = points.maxOf { it.cumulativeRevenue.toDouble() }

        // Keep at least a small positive scale on each axis so one-sided entries still render cleanly
        val scaleX = if (maxExpense > 0.0) maxExpense * 1.1 else max(maxRevenue * 1.1, 1.0)
        val scaleY = if (maxRevenue > 0.0) maxRevenue * 1.1 else max(maxExpense * 1.1, 1.0)

        // Optional break-even guide if scales are comparable
        val sharedMax = minOf(scaleX, scaleY)
        if (sharedMax > 0.0) {
            val endParityX = chartLeft + (sharedMax / scaleX).toFloat() * chartW
            val endParityY = chartBottom - (sharedMax / scaleY).toFloat() * chartH
            canvas.drawLine(chartLeft, chartBottom, endParityX, endParityY, parityPaint)
        }

        // Y-axis tick labels
        labelPaint.textAlign = Paint.Align.RIGHT
        val tickBaselineOffset = dpToPx(3.5f)
        canvas.drawText(formatCompact(scaleY, currencySymbol), chartLeft - dpToPx(6f), chartTop + tickBaselineOffset, labelPaint)
        canvas.drawText(formatCompact(scaleY / 2.0, currencySymbol), chartLeft - dpToPx(6f), midY + tickBaselineOffset, labelPaint)
        canvas.drawText("${currencySymbol}0", chartLeft - dpToPx(6f), chartBottom + tickBaselineOffset, labelPaint)

        // X-axis tick labels
        val xLabelY = chartBottom + dpToPx(15f)
        labelPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("${currencySymbol}0", chartLeft, xLabelY, labelPaint)
        labelPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(formatCompact(scaleX / 2.0, currencySymbol), midX, xLabelY, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(formatCompact(scaleX, currencySymbol), chartRight, xLabelY, labelPaint)

        // Build cumulative growth path
        trajectoryPath.reset()
        val mappedCoords = points.map { pt ->
            val px = chartLeft + (pt.cumulativeExpenses.toDouble() / scaleX).toFloat().coerceIn(0f, 1f) * chartW
            val py = chartBottom - (pt.cumulativeRevenue.toDouble() / scaleY).toFloat().coerceIn(0f, 1f) * chartH
            Triple(px, py, pt.entryType)
        }

        mappedCoords.forEachIndexed { idx, (px, py, _) ->
            if (idx == 0) trajectoryPath.moveTo(px, py) else trajectoryPath.lineTo(px, py)
        }
        canvas.drawPath(trajectoryPath, linePaint)

        // Draw step points (skip dense intermediate dots if > 40 points to keep graphics minimal)
        val stepRadius = dpToPx(3.5f)
        val drawEvery = if (mappedCoords.size > 40) mappedCoords.size / 25 else 1
        mappedCoords.forEachIndexed { idx, (px, py, type) ->
            if (idx == 0) return@forEachIndexed
            val isLast = idx == mappedCoords.lastIndex
            if (isLast || idx % drawEvery == 0) {
                val dotPaint = if (type == LedgerType.EXPENSE) expenseDotPaint else revenueDotPaint
                val r = if (isLast) dpToPx(5.5f) else stepRadius
                canvas.drawCircle(px, py, r, dotPaint)
                if (isLast) {
                    canvas.drawCircle(px, py, r, endpointRingPaint)
                }
            }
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
