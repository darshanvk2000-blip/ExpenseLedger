package com.graduation.expenseledger.ui.ledger

import android.app.DatePickerDialog
import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.databinding.DialogLedgerEntryBinding
import com.graduation.expenseledger.databinding.FragmentLedgerBinding
import com.graduation.expenseledger.model.LedgerEntry
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.model.TimePeriod
import com.graduation.expenseledger.util.AmountFormatter
import com.graduation.expenseledger.util.BillScanner
import com.graduation.expenseledger.util.BillStorage
import com.graduation.expenseledger.util.MaxDigitsInputFilter
import com.graduation.expenseledger.util.ParsedBill
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Reusable ledger fragment serving both Expenses and Revenue.
 * Includes bottom-right system camera bill capture (both on the screen and inside the add dialog)
 * with on-device OCR auto-registration for all kinds of expenses and revenue bills.
 */
class LedgerFragment : Fragment() {

    private var _binding: FragmentLedgerBinding? = null
    private val binding get() = _binding!!

    private lateinit var ledgerType: LedgerType
    private lateinit var repository: LedgerRepository
    private lateinit var adapter: LedgerAdapter

    private var selectedPeriod: TimePeriod = TimePeriod.MONTHLY
    private val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private var pendingCaptureTarget: BillStorage.CaptureTarget? = null
    private var dialogCaptureCallback: ((String, ParsedBill) -> Unit)? = null

    private val takeBillPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val target = pendingCaptureTarget
        pendingCaptureTarget = null

        val callback = dialogCaptureCallback
        dialogCaptureCallback = null

        if (!success || target == null || !target.file.exists() || target.file.length() == 0L) {
            target?.file?.delete()
            return@registerForActivityResult
        }

        val savedPath = BillStorage.optimizeCapturedBill(target.file)
        if (_binding != null) {
            binding.pbScanningBill.visibility = View.VISIBLE
        }

        BillScanner.scanBill(
            context = requireContext(),
            imageUri = target.contentUri,
            ledgerType = ledgerType
        ) { parsed ->
            if (_binding != null) {
                binding.pbScanningBill.visibility = View.GONE
            }
            if (!isAdded) return@scanBill

            if (callback != null) {
                callback(savedPath, parsed)
            } else {
                handleDirectCameraBillCapture(savedPath, parsed)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val rawType = arguments?.getString(ARG_LEDGER_TYPE) ?: LedgerType.EXPENSE.dbValue
        ledgerType = LedgerType.fromDbValue(rawType)
        savedInstanceState?.getString(STATE_SELECTED_PERIOD)?.let { name ->
            selectedPeriod = TimePeriod.entries.firstOrNull { it.name == name } ?: TimePeriod.MONTHLY
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLedgerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = LedgerRepository(requireContext())

        configureStaticStyle()
        setupPeriodFilter()

        adapter = LedgerAdapter(
            onItemClick = { entry -> showEntryDialog(entry) },
            onReceiptClick = { entry -> showBillImagePreview(entry) },
            onDeleteClick = { entry -> confirmDelete(entry) }
        )
        binding.rvEntries.layoutManager = LinearLayoutManager(requireContext())
        binding.rvEntries.adapter = adapter

        binding.fabCameraBill.setOnClickListener { launchSystemCamera(forOpenDialog = null) }
        binding.fabAddEntry.setOnClickListener { showEntryDialog(null) }

        refreshData()
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SELECTED_PERIOD, selectedPeriod.name)
    }

    private fun configureStaticStyle() {
        val isExpense = ledgerType == LedgerType.EXPENSE
        binding.fabAddEntry.contentDescription = getString(
            if (isExpense) R.string.add_expense else R.string.add_revenue
        )
        val accentColor = ContextCompat.getColor(
            requireContext(),
            if (isExpense) R.color.expense_accent else R.color.revenue_accent
        )
        binding.tvTotalAmount.setTextColor(accentColor)
    }

    private fun setupPeriodFilter() {
        val periods = TimePeriod.entries
        val labels = periods.map { it.displayLabel }
        val periodAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            labels
        )
        binding.actvPeriodFilter.setAdapter(periodAdapter)
        binding.actvPeriodFilter.setText(selectedPeriod.displayLabel, false)
        binding.actvPeriodFilter.setOnItemClickListener { _, _, position, _ ->
            selectedPeriod = periods[position]
            refreshData()
        }
    }

    private fun launchSystemCamera(forOpenDialog: ((String, ParsedBill) -> Unit)?) {
        val target = try {
            BillStorage.createCaptureTarget(requireContext())
        } catch (_: Exception) {
            Toast.makeText(requireContext(), R.string.camera_unavailable, Toast.LENGTH_SHORT).show()
            return
        }

        pendingCaptureTarget = target
        dialogCaptureCallback = forOpenDialog
        try {
            takeBillPhotoLauncher.launch(target.contentUri)
        } catch (_: ActivityNotFoundException) {
            pendingCaptureTarget = null
            dialogCaptureCallback = null
            target.file.delete()
            Toast.makeText(requireContext(), R.string.camera_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * When capturing directly from the bottom-right camera icon:
     * - If OCR detected a valid total amount, registers the bill immediately as a ledger entry!
     * - Otherwise opens the Add dialog pre-filled with the captured bill photo so the user can enter the amount.
     */
    private fun handleDirectCameraBillCapture(savedReceiptPath: String, parsed: ParsedBill) {
        val detectedAmount = parsed.amount
        val profile = repository.getActiveProfile()

        if (detectedAmount != null) {
            repository.insertEntry(
                LedgerEntry(
                    userId = profile.id,
                    type = ledgerType,
                    title = parsed.title,
                    category = parsed.category,
                    amount = detectedAmount,
                    note = parsed.note,
                    receiptPath = savedReceiptPath,
                    timestampMillis = System.currentTimeMillis()
                )
            )
            refreshData()
            val formatted = AmountFormatter.formatAmount(detectedAmount, profile.currencySymbol)
            Toast.makeText(
                requireContext(),
                "Bill registered: ${parsed.title} • $formatted",
                Toast.LENGTH_LONG
            ).show()
        } else {
            showEntryDialog(
                existingEntry = null,
                prefilledBill = parsed,
                prefilledReceiptPath = savedReceiptPath
            )
        }
    }

    fun refreshData() {
        if (_binding == null || !isAdded) return

        val profile = repository.getActiveProfile()
        val filteredEntries = repository.getEntriesForPeriod(ledgerType, selectedPeriod, profile.id)
        val filteredTotal = filteredEntries.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }

        val typeName = if (ledgerType == LedgerType.EXPENSE) "Expenses" else "Revenue"
        binding.tvTotalLabel.text = "${selectedPeriod.displayLabel} $typeName"
        binding.tvTotalAmount.text = AmountFormatter.formatAmount(filteredTotal, profile.currencySymbol)

        adapter.submitData(filteredEntries, profile.currencySymbol)

        if (filteredEntries.isEmpty()) {
            binding.tvEmptyState.visibility = View.VISIBLE
            binding.rvEntries.visibility = View.GONE
            binding.tvEmptyState.text = getString(
                if (ledgerType == LedgerType.EXPENSE) R.string.empty_expenses else R.string.empty_revenue
            )
        } else {
            binding.tvEmptyState.visibility = View.GONE
            binding.rvEntries.visibility = View.VISIBLE
        }
    }

    private fun showEntryDialog(
        existingEntry: LedgerEntry?,
        prefilledBill: ParsedBill? = null,
        prefilledReceiptPath: String = ""
    ) {
        val dialogBinding = DialogLedgerEntryBinding.inflate(layoutInflater)
        val isExpense = ledgerType == LedgerType.EXPENSE
        val categories = if (isExpense) AppConfig.EXPENSE_CATEGORIES else AppConfig.REVENUE_CATEGORIES

        val categoryAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            categories
        )
        dialogBinding.actvCategory.setAdapter(categoryAdapter)
        dialogBinding.etAmount.filters = arrayOf(
            MaxDigitsInputFilter(AppConfig.MAX_INTEGER_DIGITS, AppConfig.MAX_DECIMAL_DIGITS)
        )

        var selectedTimestampMillis = existingEntry?.timestampMillis ?: System.currentTimeMillis()
        var currentReceiptPath = existingEntry?.receiptPath ?: prefilledReceiptPath
        var newlyCapturedTempPath: String? = prefilledReceiptPath.takeIf { it.isNotBlank() }

        fun renderReceiptPreview(path: String) {
            val bmp = BillStorage.loadScaledBitmap(path, 140)
            if (bmp != null) {
                dialogBinding.ivDialogBillPreview.visibility = View.VISIBLE
                dialogBinding.btnRemoveBillPhoto.visibility = View.VISIBLE
                dialogBinding.ivDialogBillPreview.setImageBitmap(bmp)
            } else {
                dialogBinding.ivDialogBillPreview.visibility = View.GONE
                dialogBinding.btnRemoveBillPhoto.visibility = View.GONE
                dialogBinding.ivDialogBillPreview.setImageDrawable(null)
            }
        }

        renderReceiptPreview(currentReceiptPath)

        dialogBinding.btnRemoveBillPhoto.setOnClickListener {
            currentReceiptPath = ""
            renderReceiptPreview("")
        }

        dialogBinding.btnDialogCamera.setOnClickListener {
            launchSystemCamera { savedPath, parsed ->
                newlyCapturedTempPath = savedPath
                currentReceiptPath = savedPath
                renderReceiptPreview(savedPath)

                if (dialogBinding.etTitle.text.isNullOrBlank()) {
                    dialogBinding.etTitle.setText(parsed.title)
                }
                if (categories.contains(parsed.category)) {
                    dialogBinding.actvCategory.setText(parsed.category, false)
                }
                parsed.amount?.let { amt ->
                    dialogBinding.etAmount.setText(AmountFormatter.formatInputString(amt))
                    dialogBinding.tilAmount.error = null
                }
                if (dialogBinding.etNote.text.isNullOrBlank() && parsed.note.isNotBlank()) {
                    dialogBinding.etNote.setText(parsed.note)
                }
            }
        }

        dialogBinding.etDate.setText(dateFormatter.format(Date(selectedTimestampMillis)))
        dialogBinding.etDate.setOnClickListener {
            val cal = Calendar.getInstance().apply { timeInMillis = selectedTimestampMillis }
            DatePickerDialog(
                requireContext(),
                { _, year, month, dayOfMonth ->
                    cal.set(Calendar.YEAR, year)
                    cal.set(Calendar.MONTH, month)
                    cal.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    selectedTimestampMillis = cal.timeInMillis
                    dialogBinding.etDate.setText(dateFormatter.format(Date(selectedTimestampMillis)))
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        when {
            existingEntry != null -> {
                dialogBinding.etTitle.setText(existingEntry.title)
                dialogBinding.actvCategory.setText(existingEntry.category, false)
                dialogBinding.etAmount.setText(AmountFormatter.formatInputString(existingEntry.amount))
                dialogBinding.etNote.setText(existingEntry.note)
            }
            prefilledBill != null -> {
                dialogBinding.etTitle.setText(prefilledBill.title)
                val cat = if (categories.contains(prefilledBill.category)) prefilledBill.category else categories.first()
                dialogBinding.actvCategory.setText(cat, false)
                prefilledBill.amount?.let {
                    dialogBinding.etAmount.setText(AmountFormatter.formatInputString(it))
                }
                dialogBinding.etNote.setText(prefilledBill.note)
                if (prefilledBill.amount == null) {
                    dialogBinding.etAmount.requestFocus()
                }
            }
            else -> {
                dialogBinding.actvCategory.setText(categories.first(), false)
            }
        }

        val dialogTitleRes = when {
            existingEntry == null && isExpense -> R.string.add_expense
            existingEntry == null && !isExpense -> R.string.add_revenue
            existingEntry != null && isExpense -> R.string.edit_expense
            else -> R.string.edit_revenue
        }

        var saved = false
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(dialogTitleRes)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()

        dialog.setOnDismissListener {
            if (!saved && newlyCapturedTempPath != null && newlyCapturedTempPath != existingEntry?.receiptPath) {
                BillStorage.deleteFile(newlyCapturedTempPath)
            }
        }

        dialog.setOnShowListener {
            val saveButton = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
            saveButton.setOnClickListener {
                val title = dialogBinding.etTitle.text?.toString()?.trim().orEmpty()
                val category = dialogBinding.actvCategory.text?.toString()?.trim()
                    .takeUnless { it.isNullOrEmpty() } ?: categories.first()
                val rawAmount = dialogBinding.etAmount.text?.toString().orEmpty()
                val note = dialogBinding.etNote.text?.toString()?.trim().orEmpty()

                var hasError = false
                if (title.isEmpty()) {
                    dialogBinding.tilTitle.error = "Title is required"
                    hasError = true
                } else {
                    dialogBinding.tilTitle.error = null
                }

                val parsedAmount = AmountFormatter.parseAndValidate(rawAmount)
                if (parsedAmount is AmountFormatter.ValidationResult.Invalid) {
                    dialogBinding.tilAmount.error = parsedAmount.reason
                    hasError = true
                } else {
                    dialogBinding.tilAmount.error = null
                }

                if (hasError) return@setOnClickListener

                val amount = (parsedAmount as AmountFormatter.ValidationResult.Valid).amount
                val profile = repository.getActiveProfile()

                if (existingEntry == null) {
                    repository.insertEntry(
                        LedgerEntry(
                            userId = profile.id,
                            type = ledgerType,
                            title = title,
                            category = category,
                            amount = amount,
                            note = note,
                            receiptPath = currentReceiptPath,
                            timestampMillis = selectedTimestampMillis
                        )
                    )
                } else {
                    if (existingEntry.receiptPath.isNotBlank() && existingEntry.receiptPath != currentReceiptPath) {
                        BillStorage.deleteFile(existingEntry.receiptPath)
                    }
                    repository.updateEntry(
                        existingEntry.copy(
                            title = title,
                            category = category,
                            amount = amount,
                            note = note,
                            receiptPath = currentReceiptPath,
                            timestampMillis = selectedTimestampMillis
                        )
                    )
                }

                saved = true
                refreshData()
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun showBillImagePreview(entry: LedgerEntry) {
        val bitmap = BillStorage.loadScaledBitmap(entry.receiptPath, 1200) ?: return
        val imageView = ImageView(requireContext()).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            val pad = (12 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(entry.title)
            .setView(imageView)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun confirmDelete(entry: LedgerEntry) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm_delete_title)
            .setMessage(R.string.confirm_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                BillStorage.deleteFile(entry.receiptPath)
                repository.deleteEntry(entry.id)
                refreshData()
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_LEDGER_TYPE = "arg_ledger_type"
        private const val STATE_SELECTED_PERIOD = "state_selected_period"

        fun newInstance(type: LedgerType): LedgerFragment {
            return LedgerFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_LEDGER_TYPE, type.dbValue)
                }
            }
        }
    }
}
