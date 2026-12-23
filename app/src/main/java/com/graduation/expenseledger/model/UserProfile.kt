package com.graduation.expenseledger.model

import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.config.ThemeOption

/**
 * User profile model storing display name, email, currency, main app theme,
 * independent top-right profile/quote panel colour, and local profile picture path.
 */
data class UserProfile(
    val id: Long = AppConfig.DEFAULT_USER_ID,
    val displayName: String = "Default User",
    val email: String = "",
    val currencyCode: String = AppConfig.DEFAULT_CURRENCY_CODE,
    val currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL,
    val themeKey: String = ThemeOption.SLATE.key,
    val panelColorKey: String = PanelColorOption.INDIGO_SOFT.key,
    val avatarPath: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)
