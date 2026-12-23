package com.graduation.expenseledger.util

import com.graduation.expenseledger.model.LedgerType
import java.math.BigDecimal
import java.util.Locale

data class ParsedBill(
    val title: String,
    val category: String,
    val amount: BigDecimal?,
    val note: String
)

/**
 * Pure Kotlin bill/receipt OCR text parser supporting all common expense and revenue bills
 * (restaurant, grocery, utility, medical, fuel, tuition, rent, invoices, salary slips, etc.).
 */
object BillParser {

    private val strongTotalKeywords = listOf(
        "grand total",
        "net payable",
        "amount payable",
        "total payable",
        "net amount",
        "total amount",
        "balance due",
        "invoice total",
        "bill total",
        "amount due",
        "total due",
        "final total",
        "net total",
        "total paid",
        "amount paid",
        "you pay",
        "to pay",
        "total"
    )

    private val excludedAmountLineKeywords = listOf(
        "gstin",
        "gst no",
        "phone",
        "mobile",
        "tel",
        "fax",
        "invoice no",
        "bill no",
        "receipt no",
        "order id",
        "order no",
        "trans id",
        "utr",
        "ifsc",
        "account no",
        "card no",
        "pin code",
        "pincode",
        "qty",
        "items",
        "saving",
        "discount"
    )

    private val genericHeaderWords = setOf(
        "tax invoice",
        "invoice",
        "receipt",
        "cash memo",
        "bill",
        "welcome",
        "customer copy",
        "original",
        "duplicate",
        "estimate",
        "quotation",
        "retail invoice",
        "gst invoice"
    )

    // Matches currency-like numbers: optional currency token, integer with optional commas (Indian or Western), optional .dd
    private val currencyAmountRegex = Regex(
        """(?:₹|rs\.?|inr|\$|usd|€|eur|£|gbp|aed|sar)\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d{1,11}(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val decimalNumberRegex = Regex(
        """(?<!\d)(\d{1,3}(?:,\d{2,3})+\.\d{1,2}|\d{1,11}\.\d{1,2})(?!\d)"""
    )

    private val generalNumberRegex = Regex(
        """(?<!\d)(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d{1,11}(?:\.\d{1,2})?)(?!\d)"""
    )

    private val dateLikeRegex = Regex("""^\d{1,4}[-/.]\d{1,2}[-/.]\d{1,4}.*$""")
    private val phoneLikeRegex = Regex("""^[+]?[\d\s\-()]{8,}$""")

    fun parse(ocrText: String, ledgerType: LedgerType): ParsedBill {
        val lines = ocrText
            .lines()
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }

        val title = extractTitle(lines, ledgerType)
        val amount = extractTotalAmount(lines)
        val category = detectCategory(ocrText, ledgerType)
        val note = if (lines.isNotEmpty()) "Scanned bill" else ""

        return ParsedBill(
            title = title,
            category = category,
            amount = amount,
            note = note
        )
    }

    private fun extractTitle(lines: List<String>, ledgerType: LedgerType): String {
        val fallback = if (ledgerType == LedgerType.EXPENSE) "Bill Receipt" else "Revenue Receipt"
        for (line in lines.take(8)) {
            val lower = line.lowercase(Locale.US)
            if (line.length < 3) continue
            if (genericHeaderWords.any { lower == it || lower.startsWith("$it ") }) continue
            if (dateLikeRegex.matches(line) || phoneLikeRegex.matches(line)) continue
            if (excludedAmountLineKeywords.any { lower.contains(it) }) continue

            val letterCount = line.count { it.isLetter() }
            if (letterCount >= 3 && letterCount * 2 >= line.length) {
                return line.take(50).trim()
            }
        }
        return fallback
    }

    private fun extractTotalAmount(lines: List<String>): BigDecimal? {
        // Pass 1: Look for lines with explicit Total / Payable keywords (scan bottom-up because totals sit near the end)
        for (i in lines.indices.reversed()) {
            val line = lines[i]
            val lower = line.lowercase(Locale.US)
            if (lower.contains("sub total") || lower.contains("subtotal")) continue
            if (excludedAmountLineKeywords.any { lower.contains(it) }) continue

            val matchesTotal = strongTotalKeywords.any { lower.contains(it) }
            if (matchesTotal) {
                val sameLine = extractAmountsFromLine(line, allowPlainIntegers = true).lastOrNull()
                if (sameLine != null) return sameLine

                // Some receipts put "TOTAL" on one line and the amount on the next line
                if (i + 1 < lines.size) {
                    val nextLine = lines[i + 1]
                    val nextAmt = extractAmountsFromLine(nextLine, allowPlainIntegers = true).lastOrNull()
                    if (nextAmt != null) return nextAmt
                }
            }
        }

        // Pass 2: Look for any explicitly currency-prefixed amounts (₹, Rs., $, etc.)
        val currencyCandidates = mutableListOf<BigDecimal>()
        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            if (excludedAmountLineKeywords.any { lower.contains(it) }) continue
            currencyAmountRegex.findAll(line).forEach { match ->
                parseValidAmount(match.groupValues[1])?.let { currencyCandidates.add(it) }
            }
        }
        if (currencyCandidates.isNotEmpty()) {
            return currencyCandidates.maxOrNull()
        }

        // Pass 3: Fall back to the largest decimal monetary amount on the receipt (avoids years/phone numbers)
        val decimalCandidates = mutableListOf<BigDecimal>()
        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            if (excludedAmountLineKeywords.any { lower.contains(it) }) continue
            decimalNumberRegex.findAll(line).forEach { match ->
                parseValidAmount(match.groupValues[1])?.let { decimalCandidates.add(it) }
            }
        }
        return decimalCandidates.maxOrNull()
    }

    private fun extractAmountsFromLine(line: String, allowPlainIntegers: Boolean): List<BigDecimal> {
        val results = mutableListOf<BigDecimal>()
        currencyAmountRegex.findAll(line).forEach { match ->
            parseValidAmount(match.groupValues[1])?.let { results.add(it) }
        }
        if (results.isNotEmpty()) return results

        val regex = if (allowPlainIntegers) generalNumberRegex else decimalNumberRegex
        regex.findAll(line).forEach { match ->
            val raw = match.groupValues[1]
            // Avoid mistaking 4-digit years (e.g. 2025/2026) when line is mostly a date
            if (dateLikeRegex.matches(line)) return@forEach
            parseValidAmount(raw)?.let { results.add(it) }
        }
        return results
    }

    private fun parseValidAmount(raw: String): BigDecimal? {
        val cleaned = raw.replace(",", "").trim()
        return when (val parsed = AmountFormatter.parseAndValidate(cleaned)) {
            is AmountFormatter.ValidationResult.Valid -> parsed.amount
            is AmountFormatter.ValidationResult.Invalid -> null
        }
    }

    private fun detectCategory(text: String, ledgerType: LedgerType): String {
        val lower = text.lowercase(Locale.US)
        if (ledgerType == LedgerType.EXPENSE) {
            return when {
                containsAny(lower, "restaurant", "cafe", "coffee", "bakery", "pizza", "burger", "swiggy", "zomato", "supermarket", "grocery", "mart", "food", "kitchen", "hotel", "dining", "tea", "sweet") -> "Food"
                containsAny(lower, "electricity", "power", "water bill", "broadband", "internet", "wifi", "gas", "airtel", "jio", "bsnl", "recharge", "utility", "telecom") -> "Utilities"
                containsAny(lower, "petrol", "diesel", "fuel", "uber", "ola", "rapido", "metro", "irctc", "railway", "airline", "flight", "bus", "parking", "toll", "cab", "auto") -> "Transport"
                containsAny(lower, "pharmacy", "medical", "hospital", "clinic", "doctor", "diagnostic", "lab", "apollo", "medplus", "medicine", "health", "dental") -> "Health"
                containsAny(lower, "college", "university", "school", "tuition", "course", "book", "stationery", "exam", "academy", "institute", "library") -> "Education"
                containsAny(lower, "rent", "lease", "maintenance", "housing", "apartment", "hostel", "pg ") -> "Rent"
                containsAny(lower, "amazon", "flipkart", "myntra", "mall", "fashion", "apparel", "clothing", "electronics", "store", "retail", "shoes", "garment") -> "Shopping"
                else -> "Other"
            }
        } else {
            return when {
                containsAny(lower, "salary", "payroll", "payslip", "pay slip", "stipend", "wages") -> "Salary"
                containsAny(lower, "freelance", "consulting", "retainer", "project fee", "client") -> "Freelance"
                containsAny(lower, "invoice", "sales", "business", "shop", "gst", "merchant", "payment received") -> "Business"
                containsAny(lower, "scholarship", "grant", "fellowship", "award") -> "Scholarship"
                containsAny(lower, "dividend", "interest", "mutual fund", "stock", "brokerage", "return") -> "Investment"
                containsAny(lower, "gift", "bonus", "cashback", "reward") -> "Gift"
                else -> "Other"
            }
        }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean {
        return needles.any { haystack.contains(it) }
    }
}
