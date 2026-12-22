package com.graduation.expenseledger.util

import com.graduation.expenseledger.config.AppConfig
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Exact BigDecimal parsing, validation, and formatting for up to 11-digit ledger amounts.
 * Avoids floating-point rounding drift and scientific notation (e.g., 1.0E11).
 */
object AmountFormatter {

    sealed class ValidationResult {
        data class Valid(val amount: BigDecimal) : ValidationResult()
        data class Invalid(val reason: String) : ValidationResult()
    }

    private val validPattern = Regex(
        "^\\d{1,${AppConfig.MAX_INTEGER_DIGITS}}(\\.\\d{1,${AppConfig.MAX_DECIMAL_DIGITS}})?$"
    )

    fun parseAndValidate(rawInput: String): ValidationResult {
        val cleaned = rawInput.trim().replace(",", "")
        if (cleaned.isEmpty()) {
            return ValidationResult.Invalid("Amount is required")
        }
        if (cleaned.startsWith("-")) {
            return ValidationResult.Invalid("Amount must be greater than zero")
        }

        val normalized = if (cleaned.startsWith(".")) "0$cleaned" else cleaned
        val parts = normalized.split(".")
        if (parts.size > 2) {
            return ValidationResult.Invalid("Enter a valid numeric amount")
        }

        val integerPart = parts[0].trimStart('0').ifEmpty { "0" }
        if (integerPart.length > AppConfig.MAX_INTEGER_DIGITS) {
            return ValidationResult.Invalid(
                "Amount supports up to ${AppConfig.MAX_INTEGER_DIGITS} digits"
            )
        }

        if (parts.size == 2 && parts[1].length > AppConfig.MAX_DECIMAL_DIGITS) {
            return ValidationResult.Invalid(
                "Up to ${AppConfig.MAX_DECIMAL_DIGITS} decimal places allowed"
            )
        }

        val canonical = if (parts.size == 2 && parts[1].isNotEmpty()) {
            "$integerPart.${parts[1]}"
        } else {
            integerPart
        }

        if (!validPattern.matches(canonical)) {
            return ValidationResult.Invalid("Enter numbers only (up to 11 digits)")
        }

        val value = try {
            BigDecimal(canonical).setScale(AppConfig.MAX_DECIMAL_DIGITS, RoundingMode.HALF_UP)
        } catch (_: NumberFormatException) {
            return ValidationResult.Invalid("Enter a valid numeric amount")
        }

        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            return ValidationResult.Invalid("Amount must be greater than zero")
        }

        if (value.compareTo(AppConfig.MAX_ENTRY_AMOUNT) > 0) {
            return ValidationResult.Invalid(
                "Amount supports up to ${AppConfig.MAX_INTEGER_DIGITS} digits"
            )
        }

        return ValidationResult.Valid(value)
    }

    fun formatAmount(
        amount: BigDecimal,
        currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL,
        showSign: Boolean = false
    ): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val formatter = DecimalFormat("#,##0.00", symbols).apply {
            roundingMode = RoundingMode.HALF_UP
        }
        val absolute = amount.abs()
        val formattedNumber = formatter.format(absolute)
        val prefix = when {
            amount.signum() < 0 -> "-"
            showSign && amount.signum() > 0 -> "+"
            else -> ""
        }
        return "$prefix$currencySymbol$formattedNumber"
    }

    fun formatInputString(amount: BigDecimal): String {
        val stripped = amount.stripTrailingZeros()
        return if (stripped.scale() <= 0) {
            stripped.toPlainString()
        } else {
            amount.setScale(AppConfig.MAX_DECIMAL_DIGITS, RoundingMode.HALF_UP).toPlainString()
        }
    }

    fun formatPercentage(percentage: Double): String {
        return String.format(Locale.US, "%.1f%%", percentage)
    }
}
