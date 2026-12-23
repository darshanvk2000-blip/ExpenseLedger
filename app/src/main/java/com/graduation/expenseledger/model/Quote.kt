package com.graduation.expenseledger.model

data class Quote(
    val text: String,
    val author: String,
    val source: String = "Packaged Metadata (100k)"
) {
    fun formattedCompact(): String {
        val cleanAuthor = author.trim().ifEmpty { "Unknown" }
        return "\"$text\" — $cleanAuthor"
    }
}

data class QuoteBundleMetadata(
    val totalBundledQuotes: Int,
    val shardCount: Int,
    val quotesPerShard: Int,
    val internetSyncedCount: Int,
    val sources: List<String>
) {
    val totalAvailableQuotes: Int
        get() = totalBundledQuotes + internetSyncedCount
}
