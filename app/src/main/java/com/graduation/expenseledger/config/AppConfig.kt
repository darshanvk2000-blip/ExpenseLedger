package com.graduation.expenseledger.config

import java.math.BigDecimal

/**
 * Represents a selectable currency option in the user profile.
 */
data class CurrencyOption(
    val code: String,
    val symbol: String,
    val name: String
) {
    val displayLabel: String
        get() = "$code ($symbol) - $name"
}

/**
 * Available minimal colour themes for the main application.
 */
enum class ThemeOption(val key: String, val displayName: String) {
    SLATE("slate", "Slate Minimal (Default)"),
    OCEAN("ocean", "Ocean Blue"),
    EMERALD("emerald", "Emerald Green"),
    AMBER("amber", "Warm Amber"),
    DARK("dark", "Dark Minimal");

    companion object {
        fun fromKey(key: String?): ThemeOption {
            return entries.firstOrNull { it.key == key } ?: SLATE
        }
    }
}

/**
 * Independent colour palettes for the distinct Top-Right Profile & Quote panel.
 * Deliberately separated from [ThemeOption] so users can style this portion differently
 * from the rest of the application.
 */
enum class PanelColorOption(
    val key: String,
    val displayName: String,
    val bgColorHex: String,
    val strokeColorHex: String,
    val nameColorHex: String,
    val quoteColorHex: String
) {
    INDIGO_SOFT("indigo_soft", "Indigo Soft (Default)", "#EEF2FF", "#C7D2FE", "#312E81", "#4338CA"),
    MIDNIGHT("midnight", "Midnight Navy", "#0F172A", "#38BDF8", "#F8FAFC", "#BAE6FD"),
    TEAL_FRESH("teal_fresh", "Teal Fresh", "#CCFBF1", "#5EEAD4", "#134E4A", "#0F766E"),
    ROSE_BLUSH("rose_blush", "Rose Blush", "#FFE4E6", "#FDA4AF", "#881337", "#BE123C"),
    WARM_GOLD("warm_gold", "Warm Gold", "#FEF3C7", "#FCD34D", "#78350F", "#B45309"),
    ROYAL_PLUM("royal_plum", "Royal Plum", "#4C1D95", "#A78BFA", "#FAF5FF", "#DDD6FE"),
    FOREST_DEEP("forest_deep", "Forest Deep", "#064E3B", "#34D399", "#ECFDF5", "#A7F3D0"),
    CRIMSON_DARK("crimson_dark", "Crimson Dark", "#7F1D1D", "#FCA5A5", "#FEF2F2", "#FECACA");

    companion object {
        fun fromKey(key: String?): PanelColorOption {
            return entries.firstOrNull { it.key == key } ?: INDIGO_SOFT
        }
    }
}

/**
 * Central configuration file for quick customization.
 * Modify currencies, themes, top-right panel colours, categories, or digit limits here.
 */
object AppConfig {
    /** Maximum integer digits allowed per expense or revenue entry (up to 99,999,999,999). */
    const val MAX_INTEGER_DIGITS: Int = 11

    /** Maximum fractional decimal digits allowed per entry (e.g., .99). */
    const val MAX_DECIMAL_DIGITS: Int = 2

    /** Maximum allowed single entry value (11 nines + 2 decimal places). */
    val MAX_ENTRY_AMOUNT: BigDecimal = BigDecimal("99999999999.99")

    /** Default currency code and symbol displayed across all ledgers and charts. */
    const val DEFAULT_CURRENCY_CODE: String = "INR"
    const val DEFAULT_CURRENCY_SYMBOL: String = "₹"

    /** Default local user profile ID until multi-user profile switching is enabled. */
    const val DEFAULT_USER_ID: Long = 1L

    /** Supported currencies the user can choose from. Add or reorder freely. */
    val SUPPORTED_CURRENCIES: List<CurrencyOption> = listOf(
        CurrencyOption("INR", "₹", "Indian Rupee"),
        CurrencyOption("USD", "$", "US Dollar"),
        CurrencyOption("EUR", "€", "Euro"),
        CurrencyOption("GBP", "£", "British Pound"),
        CurrencyOption("AED", "AED ", "UAE Dirham"),
        CurrencyOption("SAR", "SAR ", "Saudi Riyal"),
        CurrencyOption("AUD", "A$", "Australian Dollar"),
        CurrencyOption("CAD", "C$", "Canadian Dollar"),
        CurrencyOption("SGD", "S$", "Singapore Dollar"),
        CurrencyOption("JPY", "¥", "Japanese Yen"),
        CurrencyOption("CNY", "¥", "Chinese Yuan"),
        CurrencyOption("CHF", "CHF ", "Swiss Franc"),
        CurrencyOption("MYR", "RM", "Malaysian Ringgit"),
        CurrencyOption("BDT", "৳", "Bangladeshi Taka"),
        CurrencyOption("PKR", "Rs", "Pakistani Rupee"),
        CurrencyOption("NPR", "रू", "Nepalese Rupee"),
        CurrencyOption("LKR", "Rs", "Sri Lankan Rupee"),
        CurrencyOption("ZAR", "R", "South African Rand")
    )

    fun findCurrencyByCode(code: String?): CurrencyOption {
        return SUPPORTED_CURRENCIES.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: SUPPORTED_CURRENCIES.first()
    }

    fun findCurrencyBySymbol(symbol: String?): CurrencyOption {
        return SUPPORTED_CURRENCIES.firstOrNull { it.symbol == symbol }
            ?: SUPPORTED_CURRENCIES.first()
    }

    /** Preset categories for the Expenses ledger. Add or rename freely. */
    val EXPENSE_CATEGORIES: List<String> = listOf(
        "Food",
        "Rent",
        "Utilities",
        "Transport",
        "Education",
        "Health",
        "Shopping",
        "Other"
    )

    /** Preset categories for the Revenue ledger. Add or rename freely. */
    val REVENUE_CATEGORIES: List<String> = listOf(
        "Salary",
        "Freelance",
        "Business",
        "Scholarship",
        "Investment",
        "Gift",
        "Other"
    )
}
