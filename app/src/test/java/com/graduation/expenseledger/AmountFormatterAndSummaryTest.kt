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

    @Test
    fun personSummaryComputesToGiveAndToReceivePercentagesAccurately() {
        val summary = com.graduation.expenseledger.model.PersonLedgerSummary(
            totalToGive = BigDecimal("4000.00"),
            totalToReceive = BigDecimal("6000.00"),
            toGiveCount = 2,
            toReceiveCount = 1
        )
        assertTrue(summary.hasData)
        assertEquals(BigDecimal("10000.00"), summary.grandTotal)
        assertEquals(BigDecimal("2000.00"), summary.netPersonBalance)
        assertEquals(40.0, summary.toGivePercentage, 0.01)
        assertEquals(60.0, summary.toReceivePercentage, 0.01)
    }

    @Test
    fun registeredPersonNetBalanceReflectsReceiveMinusGive() {
        val person = com.graduation.expenseledger.model.RegisteredPerson(
            id = 1L,
            name = "Rahul",
            pendingToGive = BigDecimal("1500.00"),
            pendingToReceive = BigDecimal("4000.00"),
            pendingCount = 2
        )
        assertEquals(BigDecimal("2500.00"), person.netBalance)
    }

    @Test
    fun cashflowDiagnosticIdentifiesOverspendingMonthAndTopDrainCategory() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        val now = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 23, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val novDate = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 10, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val decDate = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 5, 12, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val entries = listOf(
            com.graduation.expenseledger.model.LedgerEntry(
                id = 1,
                type = com.graduation.expenseledger.model.LedgerType.REVENUE,
                title = "Nov Freelance",
                category = "Freelance",
                amount = BigDecimal("2000.00"),
                timestampMillis = novDate
            ),
            com.graduation.expenseledger.model.LedgerEntry(
                id = 2,
                type = com.graduation.expenseledger.model.LedgerType.EXPENSE,
                title = "Nov Rent",
                category = "Rent",
                amount = BigDecimal("5000.00"),
                timestampMillis = novDate
            ),
            com.graduation.expenseledger.model.LedgerEntry(
                id = 3,
                type = com.graduation.expenseledger.model.LedgerType.REVENUE,
                title = "Dec Salary",
                category = "Salary",
                amount = BigDecimal("1000.00"),
                timestampMillis = decDate
            ),
            com.graduation.expenseledger.model.LedgerEntry(
                id = 4,
                type = com.graduation.expenseledger.model.LedgerType.EXPENSE,
                title = "Dec Food",
                category = "Food",
                amount = BigDecimal("1000.00"),
                timestampMillis = decDate
            )
        )

        val diagnostic = com.graduation.expenseledger.model.CashflowAnalyticsBuilder.build(
            entries = entries,
            monthsBack = 6,
            nowMillis = now,
            timeZone = tz
        )

        assertEquals(6, diagnostic.monthlyBars.size)
        assertEquals(com.graduation.expenseledger.model.HealthStatus.DEFICIT, diagnostic.healthStatus)
        assertEquals("Rent", diagnostic.topExpenseCategory?.category)
        assertEquals(83.3, diagnostic.topExpenseCategory?.percentageOfExpenses ?: 0.0, 0.2)
        assertEquals("Nov", diagnostic.worstDeficitMonth?.shortLabel)
        assertEquals(BigDecimal("-3000.00"), diagnostic.worstDeficitMonth?.net)
    }

    @Test
    fun timePeriodFiltersWeeklyMonthlyAndYearlyAccurately() {
        val tz = java.util.TimeZone.getTimeZone("UTC")
        val cal = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 23, 12, 0, 0) // Wednesday
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis

        val sameWeek = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 21, 9, 0, 0) // Monday same week
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val earlierThisMonth = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.DECEMBER, 2, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val earlierThisYear = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.MARCH, 15, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val lastYear = java.util.Calendar.getInstance(tz).apply {
            set(2025, java.util.Calendar.NOVEMBER, 10, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertTrue(com.graduation.expenseledger.model.TimePeriod.WEEKLY.contains(sameWeek, now, tz))
        assertFalse(com.graduation.expenseledger.model.TimePeriod.WEEKLY.contains(earlierThisMonth, now, tz))

        assertTrue(com.graduation.expenseledger.model.TimePeriod.MONTHLY.contains(earlierThisMonth, now, tz))
        assertFalse(com.graduation.expenseledger.model.TimePeriod.MONTHLY.contains(earlierThisYear, now, tz))

        assertTrue(com.graduation.expenseledger.model.TimePeriod.YEARLY.contains(earlierThisYear, now, tz))
        assertFalse(com.graduation.expenseledger.model.TimePeriod.YEARLY.contains(lastYear, now, tz))

        assertTrue(com.graduation.expenseledger.model.TimePeriod.ALL_TIME.contains(lastYear, now, tz))
    }

    @Test
    fun twoStepVerificationGeneratesAndValidates6DigitCodes() {
        val code = com.graduation.expenseledger.util.TwoStepVerificationDialog.generateVerificationCode()
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })
        assertTrue(com.graduation.expenseledger.util.TwoStepVerificationDialog.isCodeValid(code, code))
        assertTrue(
            com.graduation.expenseledger.util.TwoStepVerificationDialog.isCodeValid(
                code,
                "${code.substring(0, 3)} ${code.substring(3)}"
            )
        )
        assertFalse(com.graduation.expenseledger.util.TwoStepVerificationDialog.isCodeValid(code, "000000"))
        assertFalse(com.graduation.expenseledger.util.TwoStepVerificationDialog.isCodeValid(code, "123"))
    }

    @Test
    fun billParserExtractsTitleCategoryAndTotalFromExpenseBills() {
        val restaurantBill = """
            TAX INVOICE
            Aroma Coffee House
            Phone: 9876543210
            GSTIN: 29ABCDE1234F1Z5
            Cappuccino       250.00
            Sandwich         900.00
            Sub Total       1150.00
            CGST 4%           47.75
            SGST 4%           47.75
            Grand Total: ₹1,245.50
        """.trimIndent()

        val parsedFood = com.graduation.expenseledger.util.BillParser.parse(
            restaurantBill,
            com.graduation.expenseledger.model.LedgerType.EXPENSE
        )
        assertEquals("Aroma Coffee House", parsedFood.title)
        assertEquals("Food", parsedFood.category)
        assertEquals(BigDecimal("1245.50"), parsedFood.amount)

        val electricityBill = """
            BESCOM Electricity Utility
            Bill No: 8829104
            Amount Payable
            Rs. 3,450
        """.trimIndent()
        val parsedUtil = com.graduation.expenseledger.util.BillParser.parse(
            electricityBill,
            com.graduation.expenseledger.model.LedgerType.EXPENSE
        )
        assertEquals("Utilities", parsedUtil.category)
        assertEquals(BigDecimal("3450.00"), parsedUtil.amount)
    }

    @Test
    fun billParserExtractsRevenueInvoiceDetails() {
        val freelanceInvoice = """
            INVOICE
            Acme Consulting Client
            Project Fee Retainer
            Invoice Total $25,000.00
        """.trimIndent()

        val parsed = com.graduation.expenseledger.util.BillParser.parse(
            freelanceInvoice,
            com.graduation.expenseledger.model.LedgerType.REVENUE
        )
        assertEquals("Acme Consulting Client", parsed.title)
        assertEquals("Freelance", parsed.category)
        assertEquals(BigDecimal("25000.00"), parsed.amount)
    }
}
