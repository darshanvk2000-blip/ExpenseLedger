package com.graduation.expenseledger.util

import android.text.InputFilter
import android.text.Spanned
import com.graduation.expenseledger.config.AppConfig

/**
 * Restricts EditText input to at most [maxIntegerDigits] digits before the decimal point
 * and [maxDecimalDigits] digits after the decimal point.
 */
class MaxDigitsInputFilter(
    private val maxIntegerDigits: Int = AppConfig.MAX_INTEGER_DIGITS,
    private val maxDecimalDigits: Int = AppConfig.MAX_DECIMAL_DIGITS
) : InputFilter {

    private val pattern = Regex("^\\d{0,$maxIntegerDigits}(\\.\\d{0,$maxDecimalDigits})?$")

    override fun filter(
        source: CharSequence,
        start: Int,
        end: Int,
        dest: Spanned,
        dstart: Int,
        dend: Int
    ): CharSequence? {
        val replacement = source.subSequence(start, end)
        val candidate = buildString {
            append(dest.subSequence(0, dstart))
            append(replacement)
            append(dest.subSequence(dend, dest.length))
        }

        if (candidate.isEmpty()) return null
        if (candidate == ".") return "0."
        return if (pattern.matches(candidate)) null else ""
    }
}
