package com.graduation.expenseledger.util

import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.annotation.StyleRes
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.ThemeOption

/**
 * Maps selectable [ThemeOption] values to Android XML styles and resolves theme color attributes.
 */
object ThemeManager {

    @StyleRes
    fun styleForTheme(themeKey: String?): Int {
        return when (ThemeOption.fromKey(themeKey)) {
            ThemeOption.SLATE -> R.style.Theme_ExpenseLedger
            ThemeOption.OCEAN -> R.style.Theme_ExpenseLedger_Ocean
            ThemeOption.EMERALD -> R.style.Theme_ExpenseLedger_Emerald
            ThemeOption.AMBER -> R.style.Theme_ExpenseLedger_Amber
            ThemeOption.DARK -> R.style.Theme_ExpenseLedger_Dark
        }
    }

    fun resolveColor(context: Context, @AttrRes attrRes: Int): Int {
        val typedValue = TypedValue()
        context.theme.resolveAttribute(attrRes, typedValue, true)
        return typedValue.data
    }
}
