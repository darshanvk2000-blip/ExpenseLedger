package com.graduation.expenseledger.ui.quote

import android.content.Context
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graduation.expenseledger.R
import com.graduation.expenseledger.data.QuoteRepository
import com.graduation.expenseledger.model.Quote
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.ExecutorService

/**
 * Displays the full motivational quote, packaged 100k metadata stats, and actions
 * to get another random quote or fetch fresh quotes live from the internet.
 */
object QuoteDialogHelper {

    fun show(
        context: Context,
        currentQuote: Quote,
        quoteRepository: QuoteRepository,
        executor: ExecutorService,
        runOnUiThread: (Runnable) -> Unit,
        onQuoteChanged: (Quote) -> Unit
    ) {
        val numberFormat = NumberFormat.getIntegerInstance(Locale.US)

        fun buildMessage(quote: Quote): String {
            val meta = quoteRepository.getMetadata()
            val bundledFormatted = numberFormat.format(meta.totalBundledQuotes)
            val syncedFormatted = numberFormat.format(meta.internetSyncedCount)
            return buildString {
                append("\"").append(quote.text).append("\"\n\n")
                append("— ").append(quote.author).append("\n\n")
                append("Source: ").append(quote.source).append("\n")
                append("Library: ").append(bundledFormatted).append(" packaged quotes")
                if (meta.internetSyncedCount > 0) {
                    append(" + ").append(syncedFormatted).append(" synced online")
                }
            }
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.quote_dialog_title)
            .setMessage(buildMessage(currentQuote))
            .setPositiveButton(R.string.action_close, null)
            .setNeutralButton(R.string.action_next_quote, null)
            .setNegativeButton(R.string.action_sync_online, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                executor.execute {
                    val nextQuote = quoteRepository.getRandomQuote()
                    runOnUiThread(Runnable {
                        onQuoteChanged(nextQuote)
                        dialog.setMessage(buildMessage(nextQuote))
                    })
                }
            }

            dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                Toast.makeText(context, R.string.quote_syncing, Toast.LENGTH_SHORT).show()
                executor.execute {
                    val liveQuote = quoteRepository.syncLiveQuotesFromInternet()
                    runOnUiThread(Runnable {
                        if (liveQuote != null) {
                            onQuoteChanged(liveQuote)
                            dialog.setMessage(buildMessage(liveQuote))
                            Toast.makeText(context, R.string.quote_sync_success, Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, R.string.quote_sync_failed, Toast.LENGTH_SHORT).show()
                        }
                    })
                }
            }
        }

        dialog.show()
    }
}
