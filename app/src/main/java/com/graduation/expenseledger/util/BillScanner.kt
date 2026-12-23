package com.graduation.expenseledger.util

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.graduation.expenseledger.model.LedgerType

/**
 * Runs on-device ML Kit OCR on a captured bill photo and returns a [ParsedBill].
 * Works completely offline with zero API keys.
 */
object BillScanner {

    fun scanBill(
        context: Context,
        imageUri: Uri,
        ledgerType: LedgerType,
        onComplete: (ParsedBill) -> Unit
    ) {
        val fallback = ParsedBill(
            title = if (ledgerType == LedgerType.EXPENSE) "Bill Receipt" else "Revenue Receipt",
            category = "Other",
            amount = null,
            note = "Scanned bill"
        )

        val image = try {
            InputImage.fromFilePath(context, imageUri)
        } catch (_: Exception) {
            onComplete(fallback)
            return
        }

        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                val parsed = BillParser.parse(visionText.text, ledgerType)
                recognizer.close()
                onComplete(parsed)
            }
            .addOnFailureListener {
                recognizer.close()
                onComplete(fallback)
            }
    }
}
