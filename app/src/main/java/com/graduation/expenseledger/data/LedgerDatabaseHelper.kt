package com.graduation.expenseledger.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.config.ThemeOption

/**
 * Local SQLite database storing ledger entries, user profiles, peer-to-peer dues,
 * and internet-synced quotes.
 * Amounts are stored as exact decimal TEXT values so 11-digit numbers never suffer float drift.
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
                $COL_TIMESTAMP INTEGER NOT NULL,
                FOREIGN KEY ($COL_USER_ID) REFERENCES $TABLE_USER_PROFILES($COL_PROFILE_ID)
            )
            """.trimIndent()
        )

        db.execSQL(
            "CREATE INDEX idx_ledger_user_type ON $TABLE_LEDGER_ENTRIES ($COL_USER_ID, $COL_TYPE, $COL_TIMESTAMP DESC)"
        )

        createSyncedQuotesTable(db)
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

    private fun createPersonTransactionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PERSON_TRANSACTIONS (
                $COL_PERSON_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PERSON_USER_ID INTEGER NOT NULL DEFAULT ${AppConfig.DEFAULT_USER_ID},
                $COL_PERSON_NAME TEXT NOT NULL,
                $COL_PERSON_DIRECTION TEXT NOT NULL,
                $COL_PERSON_AMOUNT TEXT NOT NULL,
                $COL_PERSON_NOTE TEXT NOT NULL DEFAULT '',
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
        const val DATABASE_VERSION = 4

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
        const val COL_TIMESTAMP = "timestamp"

        const val TABLE_SYNCED_QUOTES = "synced_quotes"
        const val COL_QUOTE_ID = "id"
        const val COL_QUOTE_TEXT = "quote_text"
        const val COL_QUOTE_AUTHOR = "author"
        const val COL_QUOTE_FETCHED_AT = "fetched_at"

        const val TABLE_PERSON_TRANSACTIONS = "person_transactions"
        const val COL_PERSON_ID = "id"
        const val COL_PERSON_USER_ID = "user_id"
        const val COL_PERSON_NAME = "person_name"
        const val COL_PERSON_DIRECTION = "direction"
        const val COL_PERSON_AMOUNT = "amount"
        const val COL_PERSON_NOTE = "note"
        const val COL_PERSON_TIMESTAMP = "timestamp"
    }
}
