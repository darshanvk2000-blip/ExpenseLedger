package com.graduation.expenseledger.model

import com.graduation.expenseledger.config.AppConfig
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Direction for peer-to-peer balances:
 * - [TO_GIVE]: Money the user needs to pay / give to someone.
 * - [TO_RECEIVE]: Money the user is getting back from someone.
 */
enum class PersonDirection(val dbValue: String, val displayLabel: String) {
    TO_GIVE("TO_GIVE", "To Give (You Owe)"),
    TO_RECEIVE("TO_RECEIVE", "To Receive (Getting Back)");

    companion object {
        fun fromDbValue(value: String?): PersonDirection {
            return entries.firstOrNull { it.dbValue == value } ?: TO_GIVE
        }
    }
}

data class PersonLedgerEntry(
    val id: Long = 0L,
    val userId: Long = AppConfig.DEFAULT_USER_ID,
    val personName: String,
    val direction: PersonDirection,
    val amount: BigDecimal,
    val note: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

data class PersonLedgerSummary(
    val totalToGive: BigDecimal,
    val totalToReceive: BigDecimal,
    val toGiveCount: Int,
    val toReceiveCount: Int
) {
    val grandTotal: BigDecimal
        get() = totalToGive.add(totalToReceive)

    val netPersonBalance: BigDecimal
        get() = totalToReceive.subtract(totalToGive)

    val hasData: Boolean
        get() = grandTotal.compareTo(BigDecimal.ZERO) > 0

    val toGivePercentage: Double
        get() {
            if (!hasData) return 0.0
            return totalToGive
                .multiply(BigDecimal(100))
                .divide(grandTotal, 2, RoundingMode.HALF_UP)
                .toDouble()
        }

    val toReceivePercentage: Double
        get() {
            if (!hasData) return 0.0
            return BigDecimal("100.00")
                .subtract(BigDecimal.valueOf(toGivePercentage))
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
                .coerceIn(0.0, 100.0)
        }
}
