package com.graduation.expenseledger.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class MonthlyCashflow(
    val year: Int,
    val monthZeroBased: Int,
    val shortLabel: String,
    val expenses: BigDecimal,
    val revenue: BigDecimal
) {
    val net: BigDecimal
        get() = revenue.subtract(expenses)

    val isOverspent: Boolean
        get() = expenses.compareTo(BigDecimal.ZERO) > 0 && expenses.compareTo(revenue) > 0
}

data class CategoryDrain(
    val category: String,
    val amount: BigDecimal,
    val percentageOfExpenses: Double
)

enum class HealthStatus {
    NO_DATA,
    HEALTHY,
    CAUTION,
    DEFICIT
}

data class FinancialDiagnostic(
    val monthlyBars: List<MonthlyCashflow>,
    val totalExpenses: BigDecimal,
    val totalRevenue: BigDecimal,
    val topExpenseCategory: CategoryDrain?,
    val worstDeficitMonth: MonthlyCashflow?,
    val burnRatePercent: Double,
    val healthStatus: HealthStatus
)

object CashflowAnalyticsBuilder {

    fun build(
        entries: List<LedgerEntry>,
        monthsBack: Int = 6,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): FinancialDiagnostic {
        val monthFormat = SimpleDateFormat("MMM", Locale.US).apply { this.timeZone = timeZone }

        val buckets = LinkedHashMap<Pair<Int, Int>, Pair<String, Array<BigDecimal>>>()
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, -(monthsBack - 1))
        }

        repeat(monthsBack) {
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH)
            buckets[y to m] = monthFormat.format(cal.time) to arrayOf(BigDecimal.ZERO, BigDecimal.ZERO)
            cal.add(Calendar.MONTH, 1)
        }

        var totalExpenses = BigDecimal.ZERO
        var totalRevenue = BigDecimal.ZERO
        val expenseByCategory = LinkedHashMap<String, BigDecimal>()
        val entryCal = Calendar.getInstance(timeZone)

        for (entry in entries) {
            if (entry.type == LedgerType.EXPENSE) {
                totalExpenses = totalExpenses.add(entry.amount)
                expenseByCategory[entry.category] =
                    (expenseByCategory[entry.category] ?: BigDecimal.ZERO).add(entry.amount)
            } else {
                totalRevenue = totalRevenue.add(entry.amount)
            }

            entryCal.timeInMillis = entry.timestampMillis
            val key = entryCal.get(Calendar.YEAR) to entryCal.get(Calendar.MONTH)
            val bucket = buckets[key]
            if (bucket != null) {
                if (entry.type == LedgerType.EXPENSE) {
                    bucket.second[0] = bucket.second[0].add(entry.amount)
                } else {
                    bucket.second[1] = bucket.second[1].add(entry.amount)
                }
            }
        }

        val monthlyBars = buckets.entries.map { (ym, pair) ->
            MonthlyCashflow(
                year = ym.first,
                monthZeroBased = ym.second,
                shortLabel = pair.first,
                expenses = pair.second[0],
                revenue = pair.second[1]
            )
        }

        val topDrain = if (totalExpenses.compareTo(BigDecimal.ZERO) > 0 && expenseByCategory.isNotEmpty()) {
            val top = expenseByCategory.maxByOrNull { it.value }!!
            val pct = top.value
                .multiply(BigDecimal(100))
                .divide(totalExpenses, 1, RoundingMode.HALF_UP)
                .toDouble()
            CategoryDrain(top.key, top.value, pct)
        } else {
            null
        }

        val worstDeficit = monthlyBars
            .filter { it.isOverspent }
            .minByOrNull { it.net } // most negative net

        val burnRate = when {
            totalRevenue.compareTo(BigDecimal.ZERO) > 0 ->
                totalExpenses
                    .multiply(BigDecimal(100))
                    .divide(totalRevenue, 1, RoundingMode.HALF_UP)
                    .toDouble()
            totalExpenses.compareTo(BigDecimal.ZERO) > 0 -> 100.0
            else -> 0.0
        }

        val status = when {
            totalExpenses.compareTo(BigDecimal.ZERO) == 0 && totalRevenue.compareTo(BigDecimal.ZERO) == 0 ->
                HealthStatus.NO_DATA
            totalExpenses.compareTo(totalRevenue) > 0 ->
                HealthStatus.DEFICIT
            burnRate >= 80.0 ->
                HealthStatus.CAUTION
            else ->
                HealthStatus.HEALTHY
        }

        return FinancialDiagnostic(
            monthlyBars = monthlyBars,
            totalExpenses = totalExpenses,
            totalRevenue = totalRevenue,
            topExpenseCategory = topDrain,
            worstDeficitMonth = worstDeficit,
            burnRatePercent = burnRate,
            healthStatus = status
        )
    }
}
