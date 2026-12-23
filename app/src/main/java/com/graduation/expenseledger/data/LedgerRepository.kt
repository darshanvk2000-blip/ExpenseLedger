package com.graduation.expenseledger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.config.ThemeOption
import com.graduation.expenseledger.model.CashflowAnalyticsBuilder
import com.graduation.expenseledger.model.FinancialDiagnostic
import com.graduation.expenseledger.model.LedgerEntry
import com.graduation.expenseledger.model.LedgerSummary
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.model.PeopleFilterMode
import com.graduation.expenseledger.model.PersonDirection
import com.graduation.expenseledger.model.PersonLedgerEntry
import com.graduation.expenseledger.model.PersonLedgerSummary
import com.graduation.expenseledger.model.RegisteredPerson
import com.graduation.expenseledger.model.TimePeriod
import com.graduation.expenseledger.model.UserProfile
import java.math.BigDecimal

/**
 * Repository layer separating UI screens from SQLite storage.
 * Handles Expenses, Revenue, period filtering, cashflow diagnostics,
 * registered People (To Give / To Receive + settlement), and User Profiles.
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

    fun getFinancialDiagnostic(userId: Long = AppConfig.DEFAULT_USER_ID): FinancialDiagnostic {
        return CashflowAnalyticsBuilder.build(getAllEntriesChronological(userId))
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
            put(LedgerDatabaseHelper.COL_RECEIPT_PATH, entry.receiptPath.trim())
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
            put(LedgerDatabaseHelper.COL_RECEIPT_PATH, entry.receiptPath.trim())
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

    // --- Registered People & Settleable Peer-to-Peer Ledger ---

    fun registerPerson(name: String, userId: Long = AppConfig.DEFAULT_USER_ID): RegisteredPerson {
        val cleanName = name.trim()
        val db = dbHelper.writableDatabase

        // Return existing person if already registered (case-insensitive)
        db.rawQuery(
            "SELECT ${LedgerDatabaseHelper.COL_PEOPLE_ID}, ${LedgerDatabaseHelper.COL_PEOPLE_NAME} " +
                "FROM ${LedgerDatabaseHelper.TABLE_PEOPLE} " +
                "WHERE ${LedgerDatabaseHelper.COL_PEOPLE_USER_ID} = ? AND LOWER(${LedgerDatabaseHelper.COL_PEOPLE_NAME}) = LOWER(?)",
            arrayOf(userId.toString(), cleanName)
        ).use { c ->
            if (c.moveToFirst()) {
                return RegisteredPerson(id = c.getLong(0), userId = userId, name = c.getString(1))
            }
        }

        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PEOPLE_USER_ID, userId)
            put(LedgerDatabaseHelper.COL_PEOPLE_NAME, cleanName)
            put(LedgerDatabaseHelper.COL_PEOPLE_CREATED_AT, System.currentTimeMillis())
        }
        val id = db.insertWithOnConflict(
            LedgerDatabaseHelper.TABLE_PEOPLE,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        return RegisteredPerson(id = id, userId = userId, name = cleanName)
    }

    fun getRegisteredPeople(userId: Long = AppConfig.DEFAULT_USER_ID): List<RegisteredPerson> {
        val db = dbHelper.readableDatabase
        val allActive = getPersonEntries(userId = userId, filterMode = PeopleFilterMode.ACTIVE)

        val people = mutableListOf<RegisteredPerson>()
        val cursor = db.query(
            LedgerDatabaseHelper.TABLE_PEOPLE,
            null,
            "${LedgerDatabaseHelper.COL_PEOPLE_USER_ID} = ?",
            arrayOf(userId.toString()),
            null,
            null,
            "${LedgerDatabaseHelper.COL_PEOPLE_NAME} COLLATE NOCASE ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                val pid = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PEOPLE_ID))
                val pname = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PEOPLE_NAME))
                val matching = allActive.filter { tx ->
                    tx.personId == pid || (tx.personId == 0L && tx.personName.equals(pname, ignoreCase = true))
                }
                val give = matching.filter { tx -> tx.direction == PersonDirection.TO_GIVE }
                    .fold(BigDecimal.ZERO) { acc, tx -> acc.add(tx.amount) }
                val receive = matching.filter { tx -> tx.direction == PersonDirection.TO_RECEIVE }
                    .fold(BigDecimal.ZERO) { acc, tx -> acc.add(tx.amount) }
                people.add(
                    RegisteredPerson(
                        id = pid,
                        userId = userId,
                        name = pname,
                        pendingToGive = give,
                        pendingToReceive = receive,
                        pendingCount = matching.size
                    )
                )
            }
        }
        return people
    }

    fun getPersonEntries(
        userId: Long = AppConfig.DEFAULT_USER_ID,
        personId: Long? = null,
        filterMode: PeopleFilterMode = PeopleFilterMode.ACTIVE
    ): List<PersonLedgerEntry> {
        val entries = mutableListOf<PersonLedgerEntry>()
        val db = dbHelper.readableDatabase

        val clauses = mutableListOf("${LedgerDatabaseHelper.COL_PERSON_USER_ID} = ?")
        val args = mutableListOf(userId.toString())

        if (personId != null && personId > 0L) {
            clauses.add("${LedgerDatabaseHelper.COL_PERSON_REF_ID} = ?")
            args.add(personId.toString())
        }

        when (filterMode) {
            PeopleFilterMode.ACTIVE -> {
                clauses.add("${LedgerDatabaseHelper.COL_PERSON_IS_SETTLED} = 0")
            }
            PeopleFilterMode.TO_GIVE -> {
                clauses.add("${LedgerDatabaseHelper.COL_PERSON_IS_SETTLED} = 0")
                clauses.add("${LedgerDatabaseHelper.COL_PERSON_DIRECTION} = ?")
                args.add(PersonDirection.TO_GIVE.dbValue)
            }
            PeopleFilterMode.TO_RECEIVE -> {
                clauses.add("${LedgerDatabaseHelper.COL_PERSON_IS_SETTLED} = 0")
                clauses.add("${LedgerDatabaseHelper.COL_PERSON_DIRECTION} = ?")
                args.add(PersonDirection.TO_RECEIVE.dbValue)
            }
            PeopleFilterMode.SETTLED -> {
                clauses.add("${LedgerDatabaseHelper.COL_PERSON_IS_SETTLED} = 1")
            }
        }

        val cursor = db.query(
            LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
            null,
            clauses.joinToString(" AND "),
            args.toTypedArray(),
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
                        personId = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_REF_ID)),
                        personName = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_NAME)),
                        direction = PersonDirection.fromDbValue(
                            it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_DIRECTION))
                        ),
                        amount = BigDecimal(
                            it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_AMOUNT))
                        ),
                        note = it.getString(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_NOTE)),
                        isSettled = it.getInt(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_IS_SETTLED)) == 1,
                        settledAtMillis = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_SETTLED_AT)),
                        timestampMillis = it.getLong(it.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_PERSON_TIMESTAMP))
                    )
                )
            }
        }
        return entries
    }

    /** Computes active (unsettled) To Give vs To Receive totals for the People Pie Chart. */
    fun getPersonSummary(
        userId: Long = AppConfig.DEFAULT_USER_ID,
        personId: Long? = null
    ): PersonLedgerSummary {
        val active = getPersonEntries(userId = userId, personId = personId, filterMode = PeopleFilterMode.ACTIVE)
        val toGiveList = active.filter { it.direction == PersonDirection.TO_GIVE }
        val toReceiveList = active.filter { it.direction == PersonDirection.TO_RECEIVE }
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
        val resolvedPerson = if (entry.personId > 0L) {
            RegisteredPerson(id = entry.personId, userId = entry.userId, name = entry.personName)
        } else {
            registerPerson(entry.personName, entry.userId)
        }

        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PERSON_USER_ID, entry.userId)
            put(LedgerDatabaseHelper.COL_PERSON_REF_ID, resolvedPerson.id)
            put(LedgerDatabaseHelper.COL_PERSON_NAME, resolvedPerson.name)
            put(LedgerDatabaseHelper.COL_PERSON_DIRECTION, entry.direction.dbValue)
            put(LedgerDatabaseHelper.COL_PERSON_AMOUNT, entry.amount.toPlainString())
            put(LedgerDatabaseHelper.COL_PERSON_NOTE, entry.note.trim())
            put(LedgerDatabaseHelper.COL_PERSON_IS_SETTLED, if (entry.isSettled) 1 else 0)
            put(LedgerDatabaseHelper.COL_PERSON_SETTLED_AT, entry.settledAtMillis)
            put(LedgerDatabaseHelper.COL_PERSON_TIMESTAMP, entry.timestampMillis)
        }
        return db.insert(LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS, null, values)
    }

    fun updatePersonEntry(entry: PersonLedgerEntry): Int {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PERSON_REF_ID, entry.personId)
            put(LedgerDatabaseHelper.COL_PERSON_NAME, entry.personName.trim())
            put(LedgerDatabaseHelper.COL_PERSON_DIRECTION, entry.direction.dbValue)
            put(LedgerDatabaseHelper.COL_PERSON_AMOUNT, entry.amount.toPlainString())
            put(LedgerDatabaseHelper.COL_PERSON_NOTE, entry.note.trim())
        }
        return db.update(
            LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
            values,
            "${LedgerDatabaseHelper.COL_PERSON_ID} = ?",
            arrayOf(entry.id.toString())
        )
    }

    fun settlePersonEntry(entryId: Long): Int {
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(LedgerDatabaseHelper.COL_PERSON_IS_SETTLED, 1)
            put(LedgerDatabaseHelper.COL_PERSON_SETTLED_AT, System.currentTimeMillis())
        }
        return db.update(
            LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
            values,
            "${LedgerDatabaseHelper.COL_PERSON_ID} = ?",
            arrayOf(entryId.toString())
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

    /**
     * Permanently deletes a registered person and all peer-to-peer entries recorded under them.
     */
    fun deleteRegisteredPerson(personId: Long, userId: Long = AppConfig.DEFAULT_USER_ID): Boolean {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        return try {
            db.delete(
                LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
                "${LedgerDatabaseHelper.COL_PERSON_USER_ID} = ? AND ${LedgerDatabaseHelper.COL_PERSON_REF_ID} = ?",
                arrayOf(userId.toString(), personId.toString())
            )
            val removed = db.delete(
                LedgerDatabaseHelper.TABLE_PEOPLE,
                "${LedgerDatabaseHelper.COL_PEOPLE_USER_ID} = ? AND ${LedgerDatabaseHelper.COL_PEOPLE_ID} = ?",
                arrayOf(userId.toString(), personId.toString())
            )
            db.setTransactionSuccessful()
            removed > 0
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Permanently deletes all user data (expenses, revenue, registered people, peer transactions)
     * and resets the active profile back to a clean default user.
     */
    fun deleteAndResetUserProfile(userId: Long = AppConfig.DEFAULT_USER_ID) {
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                LedgerDatabaseHelper.TABLE_LEDGER_ENTRIES,
                "${LedgerDatabaseHelper.COL_USER_ID} = ?",
                arrayOf(userId.toString())
            )
            db.delete(
                LedgerDatabaseHelper.TABLE_PERSON_TRANSACTIONS,
                "${LedgerDatabaseHelper.COL_PERSON_USER_ID} = ?",
                arrayOf(userId.toString())
            )
            db.delete(
                LedgerDatabaseHelper.TABLE_PEOPLE,
                "${LedgerDatabaseHelper.COL_PEOPLE_USER_ID} = ?",
                arrayOf(userId.toString())
            )
            val resetValues = ContentValues().apply {
                put(LedgerDatabaseHelper.COL_PROFILE_NAME, "Default User")
                put(LedgerDatabaseHelper.COL_PROFILE_EMAIL, "")
                put(LedgerDatabaseHelper.COL_PROFILE_CURRENCY_CODE, AppConfig.DEFAULT_CURRENCY_CODE)
                put(LedgerDatabaseHelper.COL_PROFILE_CURRENCY, AppConfig.DEFAULT_CURRENCY_SYMBOL)
                put(LedgerDatabaseHelper.COL_PROFILE_THEME, ThemeOption.SLATE.key)
                put(LedgerDatabaseHelper.COL_PROFILE_PANEL_COLOR, PanelColorOption.INDIGO_SOFT.key)
                put(LedgerDatabaseHelper.COL_PROFILE_AVATAR_PATH, "")
            }
            db.update(
                LedgerDatabaseHelper.TABLE_USER_PROFILES,
                resetValues,
                "${LedgerDatabaseHelper.COL_PROFILE_ID} = ?",
                arrayOf(userId.toString())
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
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
        val receiptIdx = cursor.getColumnIndex(LedgerDatabaseHelper.COL_RECEIPT_PATH)
        val receiptPath = if (receiptIdx >= 0) cursor.getString(receiptIdx).orEmpty() else ""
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
            receiptPath = receiptPath,
            timestampMillis = cursor.getLong(
                cursor.getColumnIndexOrThrow(LedgerDatabaseHelper.COL_TIMESTAMP)
            )
        )
    }
}
