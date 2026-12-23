package com.graduation.expenseledger.data

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import com.graduation.expenseledger.model.Quote
import com.graduation.expenseledger.model.QuoteBundleMetadata
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlin.random.Random

/**
 * Manages the 100,000 motivational quotes packaged inside the application assets/metadata
 * plus optional live internet quote downloads persisted in SQLite.
 */
class QuoteRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dbHelper = LedgerDatabaseHelper(appContext)

    private val assetDir: String
    private val metadataAssetFile: String
    private val manifestBundledCount: Int

    init {
        val meta = readManifestMetadata()
        assetDir = meta.first
        metadataAssetFile = meta.second
        manifestBundledCount = meta.third
    }

    private fun readManifestMetadata(): Triple<String, String, Int> {
        return try {
            @Suppress("DEPRECATION")
            val appInfo = appContext.packageManager.getApplicationInfo(
                appContext.packageName,
                PackageManager.GET_META_DATA
            )
            val bundle = appInfo.metaData
            val dir = bundle?.getString(META_QUOTES_ASSET_DIR) ?: DEFAULT_ASSET_DIR
            val metaFile = bundle?.getString(META_QUOTES_METADATA_FILE) ?: DEFAULT_METADATA_FILE
            val count = bundle?.getInt(META_QUOTES_BUNDLED_COUNT, DEFAULT_BUNDLED_COUNT)
                ?: DEFAULT_BUNDLED_COUNT
            Triple(dir, metaFile, count)
        } catch (_: Exception) {
            Triple(DEFAULT_ASSET_DIR, DEFAULT_METADATA_FILE, DEFAULT_BUNDLED_COUNT)
        }
    }

    fun getMetadata(): QuoteBundleMetadata {
        var totalBundled = manifestBundledCount
        var shardCount = DEFAULT_SHARD_COUNT
        var quotesPerShard = DEFAULT_QUOTES_PER_SHARD
        val sources = mutableListOf<String>()

        try {
            val raw = appContext.assets.open(metadataAssetFile).bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            totalBundled = json.optInt("totalQuotes", totalBundled)
            shardCount = json.optInt("shardCount", shardCount)
            quotesPerShard = json.optInt("quotesPerShard", quotesPerShard)
            val srcArray = json.optJSONArray("sources")
            if (srcArray != null) {
                for (i in 0 until srcArray.length()) {
                    sources.add(srcArray.optString(i))
                }
            }
        } catch (_: Exception) {
            sources.add("Packaged Offline Archive")
        }

        return QuoteBundleMetadata(
            totalBundledQuotes = totalBundled,
            shardCount = shardCount.coerceAtLeast(1),
            quotesPerShard = quotesPerShard.coerceAtLeast(1),
            internetSyncedCount = getSyncedQuoteCount(),
            sources = sources
        )
    }

    /**
     * Picks a random quote silently in milliseconds by reading a single compressed shard
     * out of the 100,000 packaged quotes or the locally cached internet quotes, avoiding
     * repeating [excludeText].
     */
    fun getRandomQuote(excludeText: String? = null): Quote {
        val syncedCount = getSyncedQuoteCount()
        if (syncedCount > 0 && Random.nextInt(100) < 35) {
            getRandomSyncedQuote(excludeText)?.let { return it }
        }
        repeat(3) {
            val candidate = getRandomBundledQuote()
            if (candidate != null && candidate.text != excludeText) {
                return candidate
            }
        }
        return getRandomBundledQuote() ?: FALLBACK_QUOTE
    }

    fun getRandomBundledQuote(): Quote? {
        val meta = getMetadata()
        val shardIndex = Random.nextInt(meta.shardCount)
        val shardFile = String.format(Locale.US, "%s/chunk_%02d.tsv.gz", assetDir, shardIndex)

        return try {
            appContext.assets.open(shardFile).use { rawStream ->
                GZIPInputStream(rawStream).use { gzStream ->
                    BufferedReader(InputStreamReader(gzStream, Charsets.UTF_8)).use { reader ->
                        val lines = reader.readLines().filter { it.isNotBlank() }
                        if (lines.isEmpty()) return null
                        parseTsvQuoteLine(
                            line = lines[Random.nextInt(lines.size)],
                            sourceLabel = "Packaged Metadata (${meta.totalBundledQuotes} quotes)"
                        )
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Silently downloads fresh random motivational quotes from the internet on a background thread
     * and stores them in SQLite alongside the 100,000 packaged quotes.
     * Returns a freshly downloaded quote (preferring one different from [excludeText]) or null if offline.
     */
    fun syncLiveQuotesFromInternet(excludeText: String? = null): Quote? {
        val fetched = fetchFromDummyJson() ?: fetchFromZenQuotes() ?: return null
        if (fetched.isEmpty()) return null

        val db = dbHelper.writableDatabase
        val now = System.currentTimeMillis()
        for (quote in fetched) {
            val values = ContentValues().apply {
                put(LedgerDatabaseHelper.COL_QUOTE_TEXT, quote.text)
                put(LedgerDatabaseHelper.COL_QUOTE_AUTHOR, quote.author)
                put(LedgerDatabaseHelper.COL_QUOTE_FETCHED_AT, now)
            }
            db.insertWithOnConflict(
                LedgerDatabaseHelper.TABLE_SYNCED_QUOTES,
                null,
                values,
                android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
            )
        }
        return fetched.firstOrNull { it.text != excludeText } ?: fetched.first()
    }

    private fun fetchFromDummyJson(): List<Quote>? {
        return try {
            val url = URL("https://dummyjson.com/quotes/random/10")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2000
                readTimeout = 2000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val arr = JSONArray(body)
            val result = mutableListOf<Quote>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("quote").trim()
                val author = obj.optString("author").trim().ifEmpty { "Unknown" }
                if (text.length in 10..200) {
                    result.add(Quote(text = text, author = author, source = "Live Internet Sync"))
                }
            }
            result.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchFromZenQuotes(): List<Quote>? {
        return try {
            val url = URL("https://zenquotes.io/api/random")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2000
                readTimeout = 2000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                return null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val arr = JSONArray(body)
            val result = mutableListOf<Quote>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("q").trim()
                val author = obj.optString("a").trim().ifEmpty { "Unknown" }
                if (text.length in 10..200) {
                    result.add(Quote(text = text, author = author, source = "Live Internet Sync"))
                }
            }
            result.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun getSyncedQuoteCount(): Int {
        val db = dbHelper.readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM ${LedgerDatabaseHelper.TABLE_SYNCED_QUOTES}", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    private fun getRandomSyncedQuote(excludeText: String? = null): Quote? {
        val db = dbHelper.readableDatabase
        val cursor = if (!excludeText.isNullOrBlank()) {
            db.rawQuery(
                "SELECT ${LedgerDatabaseHelper.COL_QUOTE_TEXT}, ${LedgerDatabaseHelper.COL_QUOTE_AUTHOR} " +
                    "FROM ${LedgerDatabaseHelper.TABLE_SYNCED_QUOTES} " +
                    "WHERE ${LedgerDatabaseHelper.COL_QUOTE_TEXT} != ? ORDER BY RANDOM() LIMIT 1",
                arrayOf(excludeText)
            )
        } else {
            db.rawQuery(
                "SELECT ${LedgerDatabaseHelper.COL_QUOTE_TEXT}, ${LedgerDatabaseHelper.COL_QUOTE_AUTHOR} " +
                    "FROM ${LedgerDatabaseHelper.TABLE_SYNCED_QUOTES} ORDER BY RANDOM() LIMIT 1",
                null
            )
        }
        cursor.use { c ->
            if (c.moveToFirst()) {
                return Quote(
                    text = c.getString(0),
                    author = c.getString(1),
                    source = "Internet Synced Cache"
                )
            }
        }
        return null
    }

    companion object {
        const val META_QUOTES_ASSET_DIR = "com.graduation.expenseledger.QUOTES_ASSET_DIR"
        const val META_QUOTES_BUNDLED_COUNT = "com.graduation.expenseledger.QUOTES_BUNDLED_COUNT"
        const val META_QUOTES_METADATA_FILE = "com.graduation.expenseledger.QUOTES_METADATA_FILE"

        private const val DEFAULT_ASSET_DIR = "quotes"
        private const val DEFAULT_METADATA_FILE = "quotes/metadata.json"
        private const val DEFAULT_BUNDLED_COUNT = 100_000
        private const val DEFAULT_SHARD_COUNT = 100
        private const val DEFAULT_QUOTES_PER_SHARD = 1_000

        val FALLBACK_QUOTE = Quote(
            text = "Small disciplined steps every day lead to massive results.",
            author = "Expense Ledger",
            source = "Built-in Fallback"
        )

        fun parseTsvQuoteLine(line: String, sourceLabel: String = "Packaged Metadata"): Quote? {
            val parts = line.split("\t", limit = 2)
            val text = parts.getOrNull(0)?.trim().orEmpty()
            if (text.isEmpty()) return null
            val author = parts.getOrNull(1)?.trim().takeUnless { it.isNullOrEmpty() } ?: "Unknown"
            return Quote(text = text, author = author, source = sourceLabel)
        }
    }
}
