package com.graduation.expenseledger.model

import java.math.BigDecimal

/**
 * Represents one cumulative point on the growing Expenses (X) vs Revenue (Y) graph.
 */
data class GrowthPoint(
    val cumulativeExpenses: BigDecimal,
    val cumulativeRevenue: BigDecimal,
    val entryType: LedgerType? = null, // null for initial (0, 0) origin
    val timestampMillis: Long = 0L
)

object GrowthSeriesBuilder {
    /**
     * Builds a cumulative growth trajectory starting from (0, 0) across all chronological
     * expense and revenue entries so the graph grows continuously as entries are added.
     */
    fun build(entriesChronological: List<LedgerEntry>): List<GrowthPoint> {
        if (entriesChronological.isEmpty()) return emptyList()

        val sorted = entriesChronological.sortedWith(
            compareBy<LedgerEntry> { it.timestampMillis }.thenBy { it.id }
        )

        val points = mutableListOf(
            GrowthPoint(
                cumulativeExpenses = BigDecimal.ZERO,
                cumulativeRevenue = BigDecimal.ZERO,
                entryType = null,
                timestampMillis = sorted.first().timestampMillis
            )
        )

        var runningExpenses = BigDecimal.ZERO
        var runningRevenue = BigDecimal.ZERO

        for (entry in sorted) {
            if (entry.type == LedgerType.EXPENSE) {
                runningExpenses = runningExpenses.add(entry.amount)
            } else {
                runningRevenue = runningRevenue.add(entry.amount)
            }
            points.add(
                GrowthPoint(
                    cumulativeExpenses = runningExpenses,
                    cumulativeRevenue = runningRevenue,
                    entryType = entry.type,
                    timestampMillis = entry.timestampMillis
                )
            )
        }

        return points
    }
}
