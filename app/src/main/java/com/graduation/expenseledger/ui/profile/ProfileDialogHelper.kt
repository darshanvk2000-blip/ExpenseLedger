package com.graduation.expenseledger.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.config.CurrencyOption
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.config.ThemeOption
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.databinding.DialogProfileBinding
import com.graduation.expenseledger.util.AvatarStorage

/**
 * Profile & Appearance editor supporting local profile image selection,
 * display name, currency selection, main app colour theme, and independent
 * top-right profile/quote panel colour customization.
 */
object ProfileDialogHelper {

    fun show(
        context: Context,
        repository: LedgerRepository,
        onRequestImagePick: ((Uri?) -> Unit) -> Unit,
        onProfileUpdated: (themeChanged: Boolean) -> Unit
    ) {
        val currentProfile = repository.getActiveProfile()
        val binding = DialogProfileBinding.inflate(LayoutInflater.from(context))

        val avatarSizePx = (68 * context.resources.displayMetrics.density).toInt().coerceAtLeast(96)
        val defaultPaddingPx = (6 * context.resources.displayMetrics.density).toInt()

        var pendingAvatarUri: Uri? = null
        var removeAvatarRequested = false
        var selectedCurrency: CurrencyOption = AppConfig.findCurrencyByCode(currentProfile.currencyCode)
        var selectedTheme: ThemeOption = ThemeOption.fromKey(currentProfile.themeKey)
        var selectedPanelColor: PanelColorOption = PanelColorOption.fromKey(currentProfile.panelColorKey)

        fun applyAvatarBitmap(bitmap: Bitmap?) {
            if (bitmap != null) {
                binding.ivProfileAvatar.setPadding(0, 0, 0, 0)
                binding.ivProfileAvatar.setImageBitmap(bitmap)
                binding.btnRemovePhoto.visibility = View.VISIBLE
            } else {
                binding.ivProfileAvatar.setPadding(
                    defaultPaddingPx,
                    defaultPaddingPx,
                    defaultPaddingPx,
                    defaultPaddingPx
                )
                binding.ivProfileAvatar.setImageResource(R.drawable.ic_profile)
                binding.btnRemovePhoto.visibility = View.GONE
            }
        }

        applyAvatarBitmap(AvatarStorage.loadCircularBitmap(currentProfile.avatarPath, avatarSizePx))

        binding.tvProfileHeaderName.text = currentProfile.displayName.ifBlank { "Default User" }
        binding.etProfileName.setText(currentProfile.displayName)
        binding.etProfileEmail.setText(currentProfile.email)

        // Currency dropdown setup
        val currencyLabels = AppConfig.SUPPORTED_CURRENCIES.map { it.displayLabel }
        val currencyAdapter = ArrayAdapter(
            context,
            android.R.layout.simple_dropdown_item_1line,
            currencyLabels
        )
        binding.actvCurrency.setAdapter(currencyAdapter)
        binding.actvCurrency.setText(selectedCurrency.displayLabel, false)
        binding.actvCurrency.setOnItemClickListener { _, _, position, _ ->
            selectedCurrency = AppConfig.SUPPORTED_CURRENCIES[position]
        }

        // Main App Colour Theme dropdown setup
        val themes = ThemeOption.entries
        val themeLabels = themes.map { it.displayName }
        val themeAdapter = ArrayAdapter(
            context,
            android.R.layout.simple_dropdown_item_1line,
            themeLabels
        )
        binding.actvTheme.setAdapter(themeAdapter)
        binding.actvTheme.setText(selectedTheme.displayName, false)
        binding.actvTheme.setOnItemClickListener { _, _, position, _ ->
            selectedTheme = themes[position]
        }

        // Independent Top-Right Panel Colour dropdown setup
        val panelColors = PanelColorOption.entries
        val panelColorLabels = panelColors.map { it.displayName }
        val panelColorAdapter = ArrayAdapter(
            context,
            android.R.layout.simple_dropdown_item_1line,
            panelColorLabels
        )
        binding.actvPanelColor.setAdapter(panelColorAdapter)
        binding.actvPanelColor.setText(selectedPanelColor.displayName, false)
        binding.actvPanelColor.setOnItemClickListener { _, _, position, _ ->
            selectedPanelColor = panelColors[position]
        }

        binding.btnChoosePhoto.setOnClickListener {
            onRequestImagePick { uri ->
                if (uri != null) {
                    val previewBitmap = AvatarStorage.loadCircularBitmapFromUri(context, uri, avatarSizePx)
                    if (previewBitmap != null) {
                        pendingAvatarUri = uri
                        removeAvatarRequested = false
                        applyAvatarBitmap(previewBitmap)
                    } else {
                        Toast.makeText(context, R.string.photo_load_error, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        binding.btnRemovePhoto.setOnClickListener {
            pendingAvatarUri = null
            removeAvatarRequested = true
            applyAvatarBitmap(null)
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.profile_title)
            .setView(binding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val name = binding.etProfileName.text?.toString()?.trim()
                    .takeUnless { it.isNullOrEmpty() } ?: "Default User"
                val email = binding.etProfileEmail.text?.toString()?.trim().orEmpty()

                val finalAvatarPath = when {
                    removeAvatarRequested -> {
                        AvatarStorage.deleteAvatar(currentProfile.avatarPath)
                        ""
                    }
                    pendingAvatarUri != null -> {
                        AvatarStorage.saveAvatarFromUri(context, pendingAvatarUri!!, currentProfile.id)
                            ?: currentProfile.avatarPath
                    }
                    else -> currentProfile.avatarPath
                }

                val themeChanged = selectedTheme.key != currentProfile.themeKey

                repository.updateProfile(
                    currentProfile.copy(
                        displayName = name,
                        email = email,
                        currencyCode = selectedCurrency.code,
                        currencySymbol = selectedCurrency.symbol,
                        themeKey = selectedTheme.key,
                        panelColorKey = selectedPanelColor.key,
                        avatarPath = finalAvatarPath
                    )
                )
                onProfileUpdated(themeChanged)
            }
            .create()

        binding.btnDeleteUser.setOnClickListener {
            com.graduation.expenseledger.util.TwoStepVerificationDialog.show(
                context = context,
                step1Title = context.getString(R.string.action_delete_user),
                step1Message = "Delete user \"${currentProfile.displayName}\" and permanently erase all Expenses, Revenue, and People records?",
                finalConfirmLabel = context.getString(R.string.action_delete)
            ) {
                AvatarStorage.deleteAvatar(currentProfile.avatarPath)
                repository.deleteAndResetUserProfile(currentProfile.id)
                dialog.dismiss()
                onProfileUpdated(true)
            }
        }

        dialog.show()
    }
}
