package com.graduation.expenseledger.util

import android.content.Context
import android.view.LayoutInflater
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graduation.expenseledger.R
import com.graduation.expenseledger.databinding.DialogTwoStepVerifyBinding
import java.security.SecureRandom
import java.util.Locale

/**
 * Reusable Two-Step Verification flow protecting destructive user-deletion actions:
 * - Step 1: Explicit confirmation warning describing what will be removed.
 * - Step 2: Freshly generated 6-digit verification code challenge.
 */
object TwoStepVerificationDialog {

    private val secureRandom = SecureRandom()

    fun generateVerificationCode(): String {
        val code = secureRandom.nextInt(900_000) + 100_000
        return String.format(Locale.US, "%06d", code)
    }

    fun isCodeValid(expectedCode: String, enteredInput: String): Boolean {
        val normalized = enteredInput.trim().replace(" ", "")
        return normalized.length == 6 && normalized == expectedCode
    }

    fun show(
        context: Context,
        step1Title: String,
        step1Message: String,
        finalConfirmLabel: String = context.getString(R.string.action_delete),
        onVerified: () -> Unit
    ) {
        // Step 1 of 2: Clear warning confirmation
        MaterialAlertDialogBuilder(context)
            .setTitle("$step1Title (Step 1 of 2)")
            .setMessage(step1Message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_continue) { _, _ ->
                showStep2CodeDialog(
                    context = context,
                    title = "$step1Title (Step 2 of 2)",
                    finalConfirmLabel = finalConfirmLabel,
                    onVerified = onVerified
                )
            }
            .show()
    }

    private fun showStep2CodeDialog(
        context: Context,
        title: String,
        finalConfirmLabel: String,
        onVerified: () -> Unit
    ) {
        val expectedCode = generateVerificationCode()
        val binding = DialogTwoStepVerifyBinding.inflate(LayoutInflater.from(context))
        binding.tvVerificationCode.text = "${expectedCode.substring(0, 3)} ${expectedCode.substring(3)}"

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(binding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(finalConfirmLabel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val entered = binding.etVerifyCode.text?.toString().orEmpty()
                if (!isCodeValid(expectedCode, entered)) {
                    binding.tilVerifyCode.error = context.getString(R.string.error_invalid_code)
                    return@setOnClickListener
                }
                binding.tilVerifyCode.error = null
                dialog.dismiss()
                onVerified()
            }
        }

        dialog.show()
    }
}
