package com.graduation.expenseledger.ui.ledger

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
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
import com.graduation.expenseledger.util.MaxDigitsInputFilter
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Reusable ledger fragment serving both Expenses and Revenue.
 * Defaults to displaying Monthly totals and lets users filter display by Monthly, Weekly,
 * Yearly, or All Time via the dropdown. Supports up to 11 integer digits (+ 2 decimals).
 */
class LedgerFragment : Fragment() {

    private var _binding: FragmentLedgerBinding? = null
    private val binding get() = _binding!!

    private lateinit var ledgerType: LedgerType
    private lateinit var repository: LedgerRepository
    private lateinit var adapter: LedgerAdapter

    private var selectedPeriod: TimePeriod = TimePeriod.MONTHLY
    private val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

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
            onDeleteClick = { entry -> confirmDelete(entry) }
        )
        binding.rvEntries.layoutManager = LinearLayoutManager(requireContext())
        binding.rvEntries.adapter = adapter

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

    fun refreshData() {
        if (_binding == null || !isAdded) return

        val profile = repository.getActiveProfile()
        val filteredEntries = repository.getEntriesForPeriod(ledgerType, selectedPeriod, profile.id)
        val filteredTotal = filteredEntries.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.amount) }

        val typeName = if (ledgerType == LedgerType.EXPENSE) "Expenses" else "Revenue"
        binding.tvTotalLabel.text = "${selectedPeriod.displayLabel} $typeName"
        binding.tvTotalAmount.text = AmountFormatter.formatAmount(filteredTotal, profile.currencySymbol)

        val countLabel = if (filteredEntries.size == 1) "1 entry" else "${filteredEntries.size} entries"
        binding.tvEntryMeta.text =
            "$countLabel • ${selectedPeriod.displayLabel} view • Up to ${AppConfig.MAX_INTEGER_DIGITS} digits"

        adapter.submitData(filteredEntries, profile.currencySymbol)

        if (filteredEntries.isEmpty()) {
            binding.tvEmptyState.visibility = View.VISIBLE
            binding.rvEntries.visibility = View.GONE
            binding.tvEmptyState.text = if (selectedPeriod == TimePeriod.ALL_TIME) {
                getString(if (ledgerType == LedgerType.EXPENSE) R.string.empty_expenses else R.string.empty_revenue)
            } else {
                "No ${typeName.lowercase(Locale.getDefault())} recorded for ${selectedPeriod.displayLabel.lowercase(Locale.getDefault())} view.\nTap + to add one."
            }
        } else {
            binding.tvEmptyState.visibility = View.GONE
            binding.rvEntries.visibility = View.VISIBLE
        }
    }

    private fun showEntryDialog(existingEntry: LedgerEntry?) {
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

        if (existingEntry != null) {
            dialogBinding.etTitle.setText(existingEntry.title)
            dialogBinding.actvCategory.setText(existingEntry.category, false)
            dialogBinding.etAmount.setText(AmountFormatter.formatInputString(existingEntry.amount))
            dialogBinding.etNote.setText(existingEntry.note)
        } else {
            dialogBinding.actvCategory.setText(categories.first(), false)
        }

        val dialogTitleRes = when {
            existingEntry == null && isExpense -> R.string.add_expense
            existingEntry == null && !isExpense -> R.string.add_revenue
            existingEntry != null && isExpense -> R.string.edit_expense
            else -> R.string.edit_revenue
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(dialogTitleRes)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()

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
                            timestampMillis = selectedTimestampMillis
                        )
                    )
                } else {
                    repository.updateEntry(
                        existingEntry.copy(
                            title = title,
                            category = category,
                            amount = amount,
                            note = note,
                            timestampMillis = selectedTimestampMillis
                        )
                    )
                }

                refreshData()
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun confirmDelete(entry: LedgerEntry) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm_delete_title)
            .setMessage(R.string.confirm_delete_message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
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
