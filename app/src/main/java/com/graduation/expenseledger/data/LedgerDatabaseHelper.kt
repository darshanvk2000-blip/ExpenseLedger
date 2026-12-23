package com.graduation.expenseledger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.config.ThemeOption

/**
 * Local SQLite database storing ledger entries, user profiles, registered people,
 * settleable peer-to-peer transactions, and internet-synced quotes.
 */
class LedgerDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_USER_PROFILES (
                $COL_PROFILE_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PROFILE_NAME TEXT NOT NULL,
                $COL_PROFILE_EMAIL TEXT NOT NULL DEFAULT '',
                $COL_PROFILE_CURRENCY_CODE TEXT NOT NULL DEFAULT '${AppConfig.DEFAULT_CURRENCY_CODE}',
                $COL_PROFILE_CURRENCY TEXT NOT NULL DEFAULT '${AppConfig.DEFAULT_CURRENCY_SYMBOL}',
                $COL_PROFILE_THEME TEXT NOT NULL DEFAULT '${ThemeOption.SLATE.key}',
                $COL_PROFILE_PANEL_COLOR TEXT NOT NULL DEFAULT '${PanelColorOption.INDIGO_SOFT.key}',
                $COL_PROFILE_AVATAR_PATH TEXT NOT NULL DEFAULT '',
                $COL_PROFILE_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_LEDGER_ENTRIES (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_USER_ID INTEGER NOT NULL DEFAULT ${AppConfig.DEFAULT_USER_ID},
                $COL_TYPE TEXT NOT NULL,
                $COL_TITLE TEXT NOT NULL,
                $COL_CATEGORY TEXT NOT NULL,
                $COL_AMOUNT TEXT NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_RECEIPT_PATH TEXT NOT NULL DEFAULT '',
                $COL_TIMESTAMP INTEGER NOT NULL,
                FOREIGN KEY ($COL_USER_ID) REFERENCES $TABLE_USER_PROFILES($COL_PROFILE_ID)
            )
            """.trimIndent()
        )

        db.execSQL(
            "CREATE INDEX idx_ledger_user_type ON $TABLE_LEDGER_ENTRIES ($COL_USER_ID, $COL_TYPE, $COL_TIMESTAMP DESC)"
        )

        createSyncedQuotesTable(db)
        createPeopleTable(db)
        createPersonTransactionsTable(db)
        seedDefaultProfile(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                "ALTER TABLE $TABLE_USER_PROFILES ADD COLUMN $COL_PROFILE_CURRENCY_CODE TEXT NOT NULL DEFAULT '${AppConfig.DEFAULT_CURRENCY_CODE}'"
            )
            db.execSQL(
                "ALTER TABLE $TABLE_USER_PROFILES ADD COLUMN $COL_PROFILE_THEME TEXT NOT NULL DEFAULT '${ThemeOption.SLATE.key}'"
            )
            db.execSQL(
                "ALTER TABLE $TABLE_USER_PROFILES ADD COLUMN $COL_PROFILE_AVATAR_PATH TEXT NOT NULL DEFAULT ''"
            )
        }
        if (oldVersion < 3) {
            db.execSQL(
                "ALTER TABLE $TABLE_USER_PROFILES ADD COLUMN $COL_PROFILE_PANEL_COLOR TEXT NOT NULL DEFAULT '${PanelColorOption.INDIGO_SOFT.key}'"
            )
            createSyncedQuotesTable(db)
        }
        if (oldVersion < 4) {
            createPersonTransactionsTable(db)
        }
        if (oldVersion < 5) {
            createPeopleTable(db)
            addColumnIfMissing(db, TABLE_PERSON_TRANSACTIONS, COL_PERSON_REF_ID, "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, TABLE_PERSON_TRANSACTIONS, COL_PERSON_IS_SETTLED, "INTEGER NOT NULL DEFAULT 0")
            addColumnIfMissing(db, TABLE_PERSON_TRANSACTIONS, COL_PERSON_SETTLED_AT, "INTEGER NOT NULL DEFAULT 0")
            migrateExistingPersonNamesToRegistry(db)
        }
        if (oldVersion < 6) {
            addColumnIfMissing(db, TABLE_LEDGER_ENTRIES, COL_RECEIPT_PATH, "TEXT NOT NULL DEFAULT ''")
        }
    }

    private fun addColumnIfMissing(
        db: SQLiteDatabase,
        table: String,
        column: String,
        definition: String
    ) {
        val cursor = db.rawQuery("PRAGMA table_info($table)", null)
        var exists = false
        cursor.use {
            val nameIdx = it.getColumnIndex("name")
            while (it.moveToNext()) {
                if (nameIdx >= 0 && it.getString(nameIdx) == column) {
                    exists = true
                    break
                }
            }
        }
        if (!exists) {
            db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }
    }

    private fun migrateExistingPersonNamesToRegistry(db: SQLiteDatabase) {
        val cursor = db.rawQuery(
            "SELECT DISTINCT $COL_PERSON_USER_ID, $COL_PERSON_NAME FROM $TABLE_PERSON_TRANSACTIONS WHERE $COL_PERSON_REF_ID = 0",
            null
        )
        val pairs = mutableListOf<Pair<Long, String>>()
        cursor.use {
            while (it.moveToNext()) {
                pairs.add(it.getLong(0) to it.getString(1))
            }
        }
        val now = System.currentTimeMillis()
        for ((userId, rawName) in pairs) {
            val cleanName = rawName.trim()
            if (cleanName.isEmpty()) continue
            val values = ContentValues().apply {
                put(COL_PEOPLE_USER_ID, userId)
                put(COL_PEOPLE_NAME, cleanName)
                put(COL_PEOPLE_CREATED_AT, now)
            }
            val personId = db.insertWithOnConflict(
                TABLE_PEOPLE,
                null,
                values,
                SQLiteDatabase.CONFLICT_IGNORE
            )
            val resolvedId = if (personId > 0) {
                personId
            } else {
                db.rawQuery(
                    "SELECT $COL_PEOPLE_ID FROM $TABLE_PEOPLE WHERE $COL_PEOPLE_USER_ID = ? AND LOWER($COL_PEOPLE_NAME) = LOWER(?)",
                    arrayOf(userId.toString(), cleanName)
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }
            }
            if (resolvedId > 0) {
                db.execSQL(
                    "UPDATE $TABLE_PERSON_TRANSACTIONS SET $COL_PERSON_REF_ID = ? WHERE $COL_PERSON_USER_ID = ? AND $COL_PERSON_NAME = ?",
                    arrayOf(resolvedId, userId, rawName)
                )
            }
        }
    }

    private fun createSyncedQuotesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SYNCED_QUOTES (
                $COL_QUOTE_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_QUOTE_TEXT TEXT NOT NULL UNIQUE,
                $COL_QUOTE_AUTHOR TEXT NOT NULL,
                $COL_QUOTE_FETCHED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createPeopleTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PEOPLE (
                $COL_PEOPLE_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PEOPLE_USER_ID INTEGER NOT NULL DEFAULT ${AppConfig.DEFAULT_USER_ID},
                $COL_PEOPLE_NAME TEXT NOT NULL,
                $COL_PEOPLE_CREATED_AT INTEGER NOT NULL,
                FOREIGN KEY ($COL_PEOPLE_USER_ID) REFERENCES $TABLE_USER_PROFILES($COL_PROFILE_ID)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_people_user_name ON $TABLE_PEOPLE ($COL_PEOPLE_USER_ID, $COL_PEOPLE_NAME COLLATE NOCASE)"
        )
    }

    private fun createPersonTransactionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PERSON_TRANSACTIONS (
                $COL_PERSON_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PERSON_USER_ID INTEGER NOT NULL DEFAULT ${AppConfig.DEFAULT_USER_ID},
                $COL_PERSON_REF_ID INTEGER NOT NULL DEFAULT 0,
                $COL_PERSON_NAME TEXT NOT NULL,
                $COL_PERSON_DIRECTION TEXT NOT NULL,
                $COL_PERSON_AMOUNT TEXT NOT NULL,
                $COL_PERSON_NOTE TEXT NOT NULL DEFAULT '',
                $COL_PERSON_IS_SETTLED INTEGER NOT NULL DEFAULT 0,
                $COL_PERSON_SETTLED_AT INTEGER NOT NULL DEFAULT 0,
                $COL_PERSON_TIMESTAMP INTEGER NOT NULL,
                FOREIGN KEY ($COL_PERSON_USER_ID) REFERENCES $TABLE_USER_PROFILES($COL_PROFILE_ID)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_person_user_dir ON $TABLE_PERSON_TRANSACTIONS ($COL_PERSON_USER_ID, $COL_PERSON_DIRECTION, $COL_PERSON_TIMESTAMP DESC)"
        )
    }

    private fun seedDefaultProfile(db: SQLiteDatabase) {
        val values = ContentValues().apply {
            put(COL_PROFILE_ID, AppConfig.DEFAULT_USER_ID)
            put(COL_PROFILE_NAME, "Default User")
            put(COL_PROFILE_EMAIL, "")
            put(COL_PROFILE_CURRENCY_CODE, AppConfig.DEFAULT_CURRENCY_CODE)
            put(COL_PROFILE_CURRENCY, AppConfig.DEFAULT_CURRENCY_SYMBOL)
            put(COL_PROFILE_THEME, ThemeOption.SLATE.key)
            put(COL_PROFILE_PANEL_COLOR, PanelColorOption.INDIGO_SOFT.key)
            put(COL_PROFILE_AVATAR_PATH, "")
            put(COL_PROFILE_CREATED_AT, System.currentTimeMillis())
        }
        db.insertWithOnConflict(
            TABLE_USER_PROFILES,
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    companion object {
        const val DATABASE_NAME = "expense_ledger.db"
        const val DATABASE_VERSION = 6

        const val TABLE_USER_PROFILES = "user_profiles"
        const val COL_PROFILE_ID = "id"
        const val COL_PROFILE_NAME = "display_name"
        const val COL_PROFILE_EMAIL = "email"
        const val COL_PROFILE_CURRENCY_CODE = "currency_code"
        const val COL_PROFILE_CURRENCY = "currency_symbol"
        const val COL_PROFILE_THEME = "theme_key"
        const val COL_PROFILE_PANEL_COLOR = "panel_color_key"
        const val COL_PROFILE_AVATAR_PATH = "avatar_path"
        const val COL_PROFILE_CREATED_AT = "created_at"

        const val TABLE_LEDGER_ENTRIES = "ledger_entries"
        const val COL_ID = "id"
        const val COL_USER_ID = "user_id"
        const val COL_TYPE = "type"
        const val COL_TITLE = "title"
        const val COL_CATEGORY = "category"
        const val COL_AMOUNT = "amount"
        const val COL_NOTE = "note"
        const val COL_RECEIPT_PATH = "receipt_path"
        const val COL_TIMESTAMP = "timestamp"

        const val TABLE_SYNCED_QUOTES = "synced_quotes"
        const val COL_QUOTE_ID = "id"
        const val COL_QUOTE_TEXT = "quote_text"
        const val COL_QUOTE_AUTHOR = "author"
        const val COL_QUOTE_FETCHED_AT = "fetched_at"

        const val TABLE_PEOPLE = "people"
        const val COL_PEOPLE_ID = "id"
        const val COL_PEOPLE_USER_ID = "user_id"
        const val COL_PEOPLE_NAME = "name"
        const val COL_PEOPLE_CREATED_AT = "created_at"

        const val TABLE_PERSON_TRANSACTIONS = "person_transactions"
        const val COL_PERSON_ID = "id"
        const val COL_PERSON_USER_ID = "user_id"
        const val COL_PERSON_REF_ID = "person_id"
        const val COL_PERSON_NAME = "person_name"
        const val COL_PERSON_DIRECTION = "direction"
        const val COL_PERSON_AMOUNT = "amount"
        const val COL_PERSON_NOTE = "note"
        const val COL_PERSON_IS_SETTLED = "is_settled"
        const val COL_PERSON_SETTLED_AT = "settled_at"
        const val COL_PERSON_TIMESTAMP = "timestamp"
    }
}
