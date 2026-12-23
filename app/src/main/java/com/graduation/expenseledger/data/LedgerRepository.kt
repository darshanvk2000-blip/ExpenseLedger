package com.graduation.expenseledger.data

import android.content.ContentValues
import android.content.Context
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.config.ThemeOption
import com.graduation.expenseledger.model.GrowthPoint
import com.graduation.expenseledger.model.GrowthSeriesBuilder
import com.graduation.expenseledger.model.LedgerEntry
import com.graduation.expenseledger.model.LedgerSummary
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.model.PersonDirection
import com.graduation.expenseledger.model.PersonLedgerEntry
import com.graduation.expenseledger.model.PersonLedgerSummary
import com.graduation.expenseledger.model.TimePeriod
import com.graduation.expenseledger.model.UserProfile
import java.math.BigDecimal

/**
 * Repository layer separating UI screens from SQLite storage.
 * Handles Expenses, Revenue, period filtering, cumulative XY growth points,
 * People (To Give / To Receive) ledgers, and User Profiles.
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
                entries.add(readLedgerEntry(it))
            }
        }
        return entries
    }

    fun getEntriesForPeriod(
        type: LedgerType,
        period: TimePeriod,
        userId: Long = AppConfig.DEFAULT_USER_ID,
        nowMillis: Long = System.currentTimeMillis()
    ): List<LedgerEntry> {
        val all = getEntries(type, userId)
        if (period == TimePeriod.ALL_TIME) return all
        return all.filter { period.contains(it.timestampMillis, nowMillis) }
    }

    fun getAllEntriesChronological(userId: Long = AppConfig.DEFAULT_USER_ID): List<LedgerEntry> {
        val entries = mutableListOf<LedgerEntry>()
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            LedgerDatabaseHelper.TABLE_LEDGER_ENTRIES,
            null,
            "${LedgerDatabaseHelper.COL_USER_ID} = ?",
            arrayOf(userId.toString()),
            null,
            null,
            "${LedgerDatabaseHelper.COL_TIMESTAMP} ASC, ${LedgerDatabaseHelper.COL_ID} ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                entries.add(readLedgerEntry(it))
            }
        }
        return entries
    }

    fun getGrowthSeries(userId: Long = AppConfig.DEFAULT_USER_ID): List<GrowthPoint> {
        return GrowthSeriesBuilder.build(getAllEntriesChronological(userId))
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
            put(LedgerDatabaseHelper.COL_TIMESTAMP, entry.timestampMillis)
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

    // --- People (To Give / To Receive) Ledger CRUD ---

    fun getPersonEntries(
        userId: Long = AppConfig.DEFAULT_USER_ID,
        directionFilter: PersonDirection? = null
    ): List<PersonLedgerEntry> {
        val entries = mutableListOf<PersonLedgerEntry>()
        val db = dbHelper.readableDatabase
        val selection = if (directionFilter == null) {
            "${LedgerDatabaseHelper.COL_PERSON_USER_ID} = ?"
        } else {
            "${LedgerDatabaseHelper.COL_PERSON_USER_ID} = ? AND ${LedgerDatabaseHelper.COL_PERSON_DIRECTION} = ?"
        }
        val args = if (directionFilter == null) {
            arrayOf(userId.toString())
        } else {
            arrayOf(userId.toString(), directionFilter.dbValue)
        }

        val cursor = db.query(
            LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
            null,
            selection,
            args,
            null,
            null,
            "${LedgerDatabaseHelper.COL_PERSON_TIMESTAMP} DESC, ${LedgerDatabaseHelper.COL_PERSON_ID} DESC"
        )
        cursor.use {
            while (it.moveToNext()) {
                entries.add(
                    PersonLedgerEntry(
                        id = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_ID)),
                        userId = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_USER_ID)),
                        personName = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_NAME)),
                        direction = PersonDirection.fromDbValue(
                            it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_DIRECTION))
                        ),
                        amount = BigDecimal(
                            it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_AMOUNT))
                        ),
                        note = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_NOTE)),
                        timestampMillis = it.getLong(
                            it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_TIMESTAMP)
                        )
                    )
                )
            }
        }
        return entries
    }

    fun getPersonSummary(userId: Long = AppConfig.DEFAULT_USER_ID): PersonLedgerSummary {
        val all = getPersonEntries(userId)
        val toGiveList = all.filter { it.direction == PersonDirection.TO_GIVE }
        val toReceiveList = all.filter { it.direction == PersonDirection.TO_RECEIVE }
        val totalToGive = toGiveList.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }
        val totalToReceive = toReceiveList.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }
        return PersonLedgerSummary(
            totalToGive = totalToGive,
            totalToReceive = totalToReceive,
            toGiveCount = toGiveList.size,
            toReceiveCount = toReceiveList.size
        )
    }

    fun insertPersonEntry(entry: PersonLedgerEntry): Long {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PERSON_USER_ID, entry.userId)
            put(LedgerDatabaseHelper.COL_PERSON_NAME, entry.personName.trim())
            put(LedgerDatabaseHelper.COL_PERSON_DIRECTION, entry.direction.dbValue)
            put(LedgerDatabaseHelper.COL_PERSON_AMOUNT, entry.amount.toPlainString())
            put(LedgerDatabaseHelper.COL_PERSON_NOTE, entry.note.trim())
            put(LedgerDatabaseHelper.COL_PERSON_TIMESTAMP, entry.timestampMillis)
        }
        return db.insert(LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS, null, values)
    }

    fun updatePersonEntry(entry: PersonLedgerEntry): Int {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PERSON_NAME, entry.personName.trim())
            put(LedgerDatabaseHelper.COL_PERSON_DIRECTION, entry.direction.dbValue)
            put(LedgerDatabaseHelper.COL_AMOUNT, entry.amount.toPlainString())
            put(LedgerDatabaseHelper.COL_PERSON_NOTE, entry.note.trim())
        }
        return db.update(
            LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
            values,
            "${LedgerDatabaseHelper.COL_PERSON_ID} = ?",
            arrayOf(entry.id.toString())
        )
    }

    fun deletePersonEntry(entryId: Long): Int {
        val db = dbHelper.writableDatabase
        return db.delete(
            LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
            "${LedgerDatabaseHelper.COL_PERSON_ID} = ?",
            arrayOf(entryId.toString())
        )
    }

    // --- User Profile ---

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
                    PanelColorOption.INDIGO_SOFT.key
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

    fun updateProfile(profile: UserProfile): Int {
        val db = dbHelper.writableDatabase
        val currency = AppConfig.findCurrencyByCode(profile.currencyCode)
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PROFILE_NAME, profile.displayName.trim())
            put(LedgerDatabaseHelper.COL_PROFILE_EMAIL, profile.email.trim())
            put(LedgerDatabaseHelper.COL_PROFILE_CURRENCY_CODE, currency.code)
            put(LedgerDatabaseHelper.COL_PROFILE_CURRENCY, currency.symbol)
            put(LedgerDatabaseHelper.COL_PROFILE_THEME, ThemeOption.fromKey(profile.themeKey).key)
            put(LedgerDatabaseHelper.COL_PROFILE_PANEL_COLOR, PanelColorOption.fromKey(profile.panelColorKey).key)
            put(LedgerDatabaseHelper.COL_PROFILE_AVATAR_PATH, profile.avatarPath.trim())
        }
        return db.update(
            LedgerDatabaseHelper.TABLE_USER_PROFILES,
            values,
            "${LedgerDatabaseHelper.COL_PROFILE_ID} = ?",
            arrayOf(profile.id.toString())
        )
    }

    private fun readLedgerEntry(cursor: android.database.Cursor): LedgerEntry {
        return LedgerEntry(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_ID)),
            userId = cursor.getLong(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_USER_ID)),
            type = LedgerType.fromDbValue(
                cursor.getString(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TYPE))
            ),
            title = cursor.getString(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TITLE)),
            category = cursor.getString(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_CATEGORY)),
            amount = BigDecimal(
                cursor.getString(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_AMOUNT))
            ),
            note = cursor.getString(cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_NOTE)),
            timestampMillis = cursor.getLong(
                cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TIMESTAMP)
            )
        )
    }
}
