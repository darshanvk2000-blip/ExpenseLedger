package com.graduation.expenseledger.model

import com.graduation.expenseledger.config.AppConfig
import java.math.BigDecimal
import java.math.RoundingMode

enum class LedgerType(val dbValue: String) {
    EXPENSE("EXPENSE"),
    REVENUE("REVENUE");

    companion object {
        fun fromDbValue(value: String): LedgerType {
            return entries.firstOrNull { it.dbValue == value } ?: EXPENSE
        }
    }
}

/**
 * Represents a single financial entry in either the Expenses or Revenue ledger.
 * Includes [userId] so future multi-user profile generation can isolate ledgers per user.
 */
data class LedgerEntry(
    val id: Long = 0L,
    val userId: Long = AppConfig.DEFAULT_USER_ID,
    val type: LedgerType,
    val title: String,
    val category: String,
    val amount: BigDecimal,
    val note: String = "",
    val receiptPath: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Aggregated totals and percentages used by the Pie Chart summary screen.
 */
data class LedgerSummary(
    val totalExpenses: BigDecimal,
    val totalRevenue: BigDecimal,
    val expenseCount: Int,
    val revenueCount: Int
) {
    val grandTotal: BigDecimal
        get() = totalExpenses.add(totalRevenue)

    val netBalance: BigDecimal
        get() = totalRevenue.subtract(totalExpenses)

    val hasData: Boolean
        get() = grandTotal.compareTo(BigDecimal.ZERO) > 0

    val expensePercentage: Double
        get() {
            if (!hasData) return 0.0
            return totalExpenses
                .multiply(BigDecimal(100))
                .divide(grandTotal, 2, RoundingMode.HALF_UP)
                .toDouble()
        }

    val revenuePercentage: Double
        get() {
            if (!hasData) return 0.0
            return BigDecimal("100.00")
                .subtract(BigDecimal.valueOf(expensePercentage))
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
                .coerceIn(0.0, 100.0)
        }
}
