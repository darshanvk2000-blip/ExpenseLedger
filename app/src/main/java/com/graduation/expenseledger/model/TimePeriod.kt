package com.graduation.expenseledger.model

import java.util.Calendar
import java.util.TimeZone

/**
 * Filter periods for displaying Expenses and Revenue totals and entries.
 * Default is [MONTHLY].
 */
enum class TimePeriod(val displayLabel: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
    YEARLY("Yearly"),
    ALL_TIME("All Time");

    /**
     * Returns the inclusive start timestamp (in epoch millis) for this period relative to [nowMillis],
     * or null for [ALL_TIME].
     */
    fun startMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (this == ALL_TIME) return null

        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        when (this) {
            MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
            WEEKLY -> {
                cal.firstDayOfWeek = Calendar.MONDAY
                val currentDow = cal.get(Calendar.DAY_OF_WEEK)
                val diffFromMonday = (currentDow - Calendar.MONDAY + 7) % 7
                cal.add(Calendar.DAY_OF_MONTH, -diffFromMonday)
            }
            YEARLY -> {
                cal.set(Calendar.MONTH, Calendar.JANUARY)
                cal.set(Calendar.DAY_OF_MONTH, 1)
            }
            ALL_TIME -> return null
        }
        return cal.timeInMillis
    }

    /**
     * Returns the exclusive end timestamp (in epoch millis) for this period relative to [nowMillis],
     * or null for [ALL_TIME].
     */
    fun endMillisExclusive(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        val start = startMillis(nowMillis, timeZone) ?: return null
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = start
        }
        when (this) {
            MONTHLY -> cal.add(Calendar.MONTH, 1)
            WEEKLY -> cal.add(Calendar.DAY_OF_MONTH, 7)
            YEARLY -> cal.add(Calendar.YEAR, 1)
            ALL_TIME -> return null
        }
        return cal.timeInMillis
    }

    fun contains(
        timestampMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val start = startMillis(nowMillis, timeZone) ?: return true
        val end = endMillisExclusive(nowMillis, timeZone) ?: return true
        return timestampMillis in start until end
    }
}
