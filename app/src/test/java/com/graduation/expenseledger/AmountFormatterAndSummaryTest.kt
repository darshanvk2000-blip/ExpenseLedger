package com.graduation.expenseledger

import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.ThemeOption
import com.graduation.expenseledger.model.LedgerSummary
import com.graduation.expenseledger.util.AmountFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class AmountFormatterAndSummaryTest {

    @Test
    fun acceptsUpTo11IntegerDigitsWithDecimals() {
        val result = AmountFormatter.parseAndValidate("99999999999.99")
        assertTrue(result is AmountFormatter.ValidationResult.Valid)
        val amount = (result as AmountFormatter.ValidationResult.Valid).amount
        assertEquals(BigDecimal("99999999999.99"), amount)
        assertEquals("₹99,999,999,999.99", AmountFormatter.formatAmount(amount, "₹"))
    }

    @Test
    fun accepts11DigitIntegerWithoutDecimals() {
        val result = AmountFormatter.parseAndValidate("12345678901")
        assertTrue(result is AmountFormatter.ValidationResult.Valid)
        val amount = (result as AmountFormatter.ValidationResult.Valid).amount
        assertEquals(BigDecimal("12345678901.00"), amount)
        assertEquals("₹12,345,678,901.00", AmountFormatter.formatAmount(amount, "₹"))
    }

    @Test
    fun rejects12IntegerDigits() {
        val result = AmountFormatter.parseAndValidate("100000000000")
        assertTrue(result is AmountFormatter.ValidationResult.Invalid)
    }

    @Test
    fun rejectsMoreThanTwoDecimalPlacesAndInvalidInputs() {
        assertTrue(AmountFormatter.parseAndValidate("100.123") is AmountFormatter.ValidationResult.Invalid)
        assertTrue(AmountFormatter.parseAndValidate("0") is AmountFormatter.ValidationResult.Invalid)
        assertTrue(AmountFormatter.parseAndValidate("-50") is AmountFormatter.ValidationResult.Invalid)
        assertTrue(AmountFormatter.parseAndValidate("") is AmountFormatter.ValidationResult.Invalid)
        assertTrue(AmountFormatter.parseAndValidate("abc") is AmountFormatter.ValidationResult.Invalid)
    }

    @Test
    fun summaryCalculatesExactPercentagesAndTotalsFor11DigitSums() {
        val expenses = BigDecimal("25000000000.00")
        val revenue = BigDecimal("75000000000.00")
        val summary = LedgerSummary(
            totalExpenses = expenses,
            totalRevenue = revenue,
            expenseCount = 2,
            revenueCount = 3
        )

        assertTrue(summary.hasData)
        assertEquals(BigDecimal("100000000000.00"), summary.grandTotal)
        assertEquals(BigDecimal("50000000000.00"), summary.netBalance)
        assertEquals(25.0, summary.expensePercentage, 0.01)
        assertEquals(75.0, summary.revenuePercentage, 0.01)
        assertEquals("25.0%", AmountFormatter.formatPercentage(summary.expensePercentage))
        assertEquals("75.0%", AmountFormatter.formatPercentage(summary.revenuePercentage))
        assertEquals("₹100,000,000,000.00", AmountFormatter.formatAmount(summary.grandTotal, "₹"))
    }

    @Test
    fun summaryHandlesEmptyAndSingleSidedData() {
        val empty = LedgerSummary(BigDecimal.ZERO, BigDecimal.ZERO, 0, 0)
        assertFalse(empty.hasData)
        assertEquals(0.0, empty.expensePercentage, 0.001)
        assertEquals(0.0, empty.revenuePercentage, 0.001)

        val expensesOnly = LedgerSummary(BigDecimal("99999999999.00"), BigDecimal.ZERO, 1, 0)
        assertTrue(expensesOnly.hasData)
        assertEquals(100.0, expensesOnly.expensePercentage, 0.01)
        assertEquals(0.0, expensesOnly.revenuePercentage, 0.01)
    }

    @Test
    fun currencyAndThemeLookupsResolveCleanlyWithFallbacks() {
        val usd = AppConfig.findCurrencyByCode("USD")
        assertEquals("$", usd.symbol)
        assertEquals("$1,250.50", AmountFormatter.formatAmount(BigDecimal("1250.50"), usd.symbol))

        val eur = AppConfig.findCurrencyByCode("eur")
        assertEquals("€", eur.symbol)

        val fallbackCurrency = AppConfig.findCurrencyByCode("UNKNOWN")
        assertEquals("INR", fallbackCurrency.code)

        assertEquals(ThemeOption.DARK, ThemeOption.fromKey("dark"))
        assertEquals(ThemeOption.OCEAN, ThemeOption.fromKey("ocean"))
        assertEquals(ThemeOption.SLATE, ThemeOption.fromKey("nonexistent"))

        assertEquals(
            com.graduation.expenseledger.config.PanelColorOption.MIDNIGHT,
            com.graduation.expenseledger.config.PanelColorOption.fromKey("midnight")
        )
        assertEquals(
            com.graduation.expenseledger.config.PanelColorOption.INDIGO_SOFT,
            com.graduation.expenseledger.config.PanelColorOption.fromKey("unknown_panel")
        )
    }

    @Test
    fun parsesBundledTsvQuoteLinesCleanly() {
        val quote = com.graduation.expenseledger.data.QuoteRepository.parseTsvQuoteLine(
            "Believe you can and you're halfway there.\tTheodore Roosevelt"
        )
        assertTrue(quote != null)
        assertEquals("Believe you can and you're halfway there.", quote?.text)
        assertEquals("Theodore Roosevelt", quote?.author)
        assertEquals(
            "\"Believe you can and you're halfway there.\" — Theodore Roosevelt",
            quote?.formattedCompact()
        )
    }
}
