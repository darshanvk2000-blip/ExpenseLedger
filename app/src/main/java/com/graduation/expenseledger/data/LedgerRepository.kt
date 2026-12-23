package com.graduation.expenseledger.data

import android.content.ContentValues
import android.content.Context
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.ThemeOption
import com.graduation.expenseledger.model.LedgerEntry
import com.graduation.expenseledger.model.LedgerSummary
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.model.UserProfile
import java.math.BigDecimal

/**
 * Repository layer separating UI screens from SQLite storage.
 * Swap SQLite for Room, Firebase, or a REST API later by updating only this class.
 */
class LedgerRepository(context: Context) {

    private val dbHelper = LedgerDatabaseHelper(context.applicationContext)

    fun getEntries(
        type: LedgerType,
        userId: Long = AppConfig.DEFAULT_USER_ID
    ): List<LedgerEntry> {
        val entries = mutableListOf<LedgerEntry>()
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            LedgerDatabaseHelper.TABLE_LEDGER_ENTRIES,
            null,
            "${LedgerDatabaseHelper.COL_USER_ID} = ? AND ${LedgerDatabaseHelper.COL_TYPE} = ?",
            arrayOf(userId.toString(), type.dbValue),
            null,
            null,
            "${LedgerDatabaseHelper.COL_TIMESTAMP} DESC, ${LedgerDatabaseHelper.COL_ID} DESC"
        )

        cursor.use {
            while (it.moveToNext()) {
                entries.add(
                    LedgerEntry(
                        id = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_ID)),
                        userId = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_USER_ID)),
                        type = LedgerType.fromDbValue(
                            it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TYPE))
                        ),
                        title = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TITLE)),
                        category = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_CATEGORY)),
                        amount = BigDecimal(
                            it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_AMOUNT))
                        ),
                        note = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_NOTE)),
                        timestampMillis = it.getLong(
                            it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TIMESTAMP)
                        )
                    )
                )
            }
        }
        return entries
    }

    fun getTotalForType(
        type: LedgerType,
        userId: Long = AppConfig.DEFAULT_USER_ID
    ): BigDecimal {
        return getEntries(type, userId).fold(BigDecimal.ZERO) { acc, item ->
            acc.add(item.amount)
        }
    }

    fun getSummary(userId: Long = AppConfig.DEFAULT_USER_ID): LedgerSummary {
        val expenses = getEntries(LedgerType.EXPENSE, userId)
        val revenues = getEntries(LedgerType.REVENUE, userId)
        val totalExpenses = expenses.fold(BigDecimal.ZERO) { acc, e -> acc.add(e.amount) }
        val totalRevenue = revenues.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.amount) }
        return LedgerSummary(
            totalExpenses = totalExpenses,
            totalRevenue = totalRevenue,
            expenseCount = expenses.size,
            revenueCount = revenues.size
        )
    }

    fun insertEntry(entry: LedgerEntry): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_USER_ID, entry.userId)
            put(LedgerDatabaseHelper.COL_TYPE, entry.type.dbValue)
            put(LedgerDatabaseHelper.COL_TITLE, entry.title.trim())
            put(LedgerDatabaseHelper.COL_CATEGORY, entry.category.trim())
            put(LedgerDatabaseHelper.COL_AMOUNT, entry.amount.toPlainString())
            put(LedgerDatabaseHelper.COL_NOTE, entry.note.trim())
            put(LedgerDatabaseHelper.COL_TIMESTAMP, entry.timestampMillis)
        }
        return db.insert(LedgerDatabaseHelper.TABLE_LEDGER_ENTRIES, null, values)
    }

    fun updateEntry(entry: LedgerEntry): Int {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_TITLE, entry.title.trim())
            put(LedgerDatabaseHelper.COL_CATEGORY, entry.category.trim())
            put(LedgerDatabaseHelper.COL_AMOUNT, entry.amount.toPlainString())
            put(LedgerDatabaseHelper.COL_NOTE, entry.note.trim())
        }
        return db.update(
            LedgerDatabaseHelper.TABLE_LEDGER_ENTRIES,
            values,
            "${LedgerDatabaseHelper.COL_ID} = ?",
            arrayOf(entry.id.toString())
        )
    }

    fun deleteEntry(entryId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(
            LedgerDatabaseHelper.TABLE_LEDGER_ENTRIES,
            "${LedgerDatabaseHelper.COL_ID} = ?",
            arrayOf(entryId.toString())
        )
    }

    /** Reads the active user profile including currency, theme, and local avatar path. */
    fun getActiveProfile(userId: Long = AppConfig.DEFAULT_USER_ID): UserProfile {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            LedgerDatabaseHelper.TABLE_USER_PROFILES,
            null,
            "${LedgerDatabaseHelper.COL_PROFILE_ID} = ?",
            arrayOf(userId.toString()),
            null,
            null,
            null
        )
        cursor.use {
            if (it.moveToFirst()) {
                val currencySymbol = it.getString(
                    it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PROFILE_CURRENCY)
                )
                val codeIndex = it.getColumnIndex(LedgerDatabaseHelper.COL_PROFILE_CURRENCY_CODE)
                val currencyCode = if (codeIndex >= 0) {
                    it.getString(codeIndex)
                } else {
                    AppConfig.findCurrencyBySymbol(currencySymbol).code
                }
                val themeIndex = it.getColumnIndex(LedgerDatabaseHelper.COL_PROFILE_THEME)
                val themeKey = if (themeIndex >= 0) {
                    it.getString(themeIndex)
                } else {
                    ThemeOption.SLATE.key
                }
                val panelIndex = it.getColumnIndex(LedgerDatabaseHelper.COL_PROFILE_PANEL_COLOR)
                val panelColorKey = if (panelIndex >= 0) {
                    it.getString(panelIndex)
                } else {
                    com.graduation.expenseledger.config.PanelColorOption.INDIGO_SOFT.key
                }
                val avatarIndex = it.getColumnIndex(LedgerDatabaseHelper.COL_PROFILE_AVATAR_PATH)
                val avatarPath = if (avatarIndex >= 0) {
                    it.getString(avatarIndex)
                } else {
                    ""
                }

                return UserProfile(
                    id = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PROFILE_ID)),
                    displayName = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PROFILE_NAME)),
                    email = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PROFILE_EMAIL)),
                    currencyCode = currencyCode,
                    currencySymbol = currencySymbol,
                    themeKey = themeKey,
                    panelColorKey = panelColorKey,
                    avatarPath = avatarPath,
                    createdAtMillis = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PROFILE_CREATED_AT))
                )
            }
        }
        return UserProfile()
    }

    /** Persists user profile updates (name, email, currency, themes, and avatar path). */
    fun updateProfile(profile: UserProfile): Int {
        val db = dbHelper.writableDatabase
        val currency = AppConfig.findCurrencyByCode(profile.currencyCode)
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PROFILE_NAME, profile.displayName.trim())
            put(LedgerDatabaseHelper.COL_PROFILE_EMAIL, profile.email.trim())
            put(LedgerDatabaseHelper.COL_PROFILE_CURRENCY_CODE, currency.code)
            put(LedgerDatabaseHelper.COL_PROFILE_CURRENCY, currency.symbol)
            put(LedgerDatabaseHelper.COL_PROFILE_THEME, ThemeOption.fromKey(profile.themeKey).key)
            put(
                LedgerDatabaseHelper.COL_PROFILE_PANEL_COLOR,
                com.graduation.expenseledger.config.PanelColorOption.fromKey(profile.panelColorKey).key
            )
            put(LedgerDatabaseHelper.COL_PROFILE_AVATAR_PATH, profile.avatarPath.trim())
        }
        return db.update(
            LedgerDatabaseHelper.TABLE_USER_PROFILES,
            values,
            "${LedgerDatabaseHelper.COL_PROFILE_ID} = ?",
            arrayOf(profile.id.toString())
        )
    }
}
