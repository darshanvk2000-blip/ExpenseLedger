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
    TO_GIVE("TO_GIVE", "To Give"),
    TO_RECEIVE("TO_RECEIVE", "To Receive");

    companion object {
        fun fromDbValue(value: String?): PersonDirection {
            return entries.firstOrNull { it.dbValue == value } ?: TO_GIVE
        }
    }
}

/**
 * Filter modes for the People ledger list.
 */
enum class PeopleFilterMode(val displayLabel: String) {
    ACTIVE("Active"),
    TO_GIVE("To Give"),
    TO_RECEIVE("To Receive"),
    SETTLED("Settled")
}

/**
 * A person registered once in the app so transactions can be added directly under them
 * without re-entering their name.
 */
data class RegisteredPerson(
    val id: Long = 0L,
    val userId: Long = AppConfig.DEFAULT_USER_ID,
    val name: String,
    val pendingToGive: BigDecimal = BigDecimal.ZERO,
    val pendingToReceive: BigDecimal = BigDecimal.ZERO,
    val pendingCount: Int = 0
) {
    /** Positive = they owe you; Negative = you owe them; Zero = settled. */
    val netBalance: BigDecimal
        get() = pendingToReceive.subtract(pendingToGive)
}

data class PersonLedgerEntry(
    val id: Long = 0L,
    val userId: Long = AppConfig.DEFAULT_USER_ID,
    val personId: Long = 0L,
    val personName: String,
    val direction: PersonDirection,
    val amount: BigDecimal,
    val note: String = "",
    val isSettled: Boolean = false,
    val settledAtMillis: Long = 0L,
    val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Summary of active (unsettled) To Give and To Receive totals for the People Pie Chart.
 */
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
