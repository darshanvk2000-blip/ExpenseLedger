package com.graduation.expenseledger.model

import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.ThemeOption

/**
 * Starter model for User Profile Generation.
 * Supports display name, email, currency selection, colour theme, and local profile picture.
 */
data class UserProfile(
    val id: Long = AppConfig.DEFAULT_USER_ID,
    val displayName: String = "Default User",
    val email: String = "",
    val currencyCode: String = AppConfig.DEFAULT_CURRENCY_CODE,
    val currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL,
    val themeKey: String = ThemeOption.SLATE.key,
    val avatarPath: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)
