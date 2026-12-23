package com.graduation.expenseledger.ui.people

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
import com.graduation.expenseledger.databinding.DialogPersonEntryBinding
import com.graduation.expenseledger.databinding.FragmentPeopleBinding
import com.graduation.expenseledger.model.PersonDirection
import com.graduation.expenseledger.model.PersonLedgerEntry
import com.graduation.expenseledger.util.AmountFormatter
import com.graduation.expenseledger.util.MaxDigitsInputFilter

/**
 * Separate section for tracking people to whom the user has to give money ("To Give")
 * and people from whom the user is getting money back ("To Receive"),
 * complete with its own dedicated Pie Chart showing percentages and total amounts.
 */
class PeopleFragment : Fragment() {

    private var _binding: FragmentPeopleBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: LedgerRepository
    private lateinit var adapter: PersonAdapter

    private var activeFilter: PersonDirection? = null // null = All

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPeopleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = LedgerRepository(requireContext())

        binding.peoplePieChart.setSliceColors(
            ContextCompat.getColor(requireContext(), R.color.people_give_accent),
            ContextCompat.getColor(requireContext(), R.color.people_receive_accent)
        )

        setupFilterDropdown()

        adapter = PersonAdapter(
            onItemClick = { entry -> showPersonDialog(entry) },
            onDeleteClick = { entry -> confirmDelete(entry) }
        )
        binding.rvPeople.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPeople.adapter = adapter

        binding.fabAddPerson.setOnClickListener { showPersonDialog(null) }

        refreshData()
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    private fun setupFilterDropdown() {
        val options = listOf("All People", "To Give", "To Receive")
        val filterAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            options
        )
        binding.actvPeopleFilter.setAdapter(filterAdapter)
        binding.actvPeopleFilter.setText(options[0], false)
        binding.actvPeopleFilter.setOnItemClickListener { _, _, position, _ ->
            activeFilter = when (position) {
                1 -> PersonDirection.TO_GIVE
                2 -> PersonDirection.TO_RECEIVE
                else -> null
            }
            refreshData()
        }
    }

    fun refreshData() {
        if (_binding == null || !isAdded) return

        val profile = repository.getActiveProfile()
        val currency = profile.currencySymbol
        val summary = repository.getPersonSummary(profile.id)
        val entries = repository.getPersonEntries(profile.id, activeFilter)

        binding.peoplePieChart.setData(
            expensePercent = summary.toGivePercentage,
            revenuePercent = summary.toReceivePercentage,
            hasData = summary.hasData
        )

        binding.tvToGivePercent.text = AmountFormatter.formatPercentage(summary.toGivePercentage)
        binding.tvToGiveTotal.text = AmountFormatter.formatAmount(summary.totalToGive, currency)

        binding.tvToReceivePercent.text = AmountFormatter.formatPercentage(summary.toReceivePercentage)
        binding.tvToReceiveTotal.text = AmountFormatter.formatAmount(summary.totalToReceive, currency)

        adapter.submitData(entries, currency)
        binding.tvPeopleEmpty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        binding.rvPeople.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun showPersonDialog(existingEntry: PersonLedgerEntry?) {
        val dialogBinding = DialogPersonEntryBinding.inflate(layoutInflater)
        val directions = PersonDirection.entries
        val directionLabels = directions.map { it.displayLabel }

        val dirAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            directionLabels
        )
        dialogBinding.actvPersonDirection.setAdapter(dirAdapter)
        dialogBinding.etPersonAmount.filters = arrayOf(
            MaxDigitsInputFilter(AppConfig.MAX_INTEGER_DIGITS, AppConfig.MAX_DECIMAL_DIGITS)
        )

        var selectedDirection = existingEntry?.direction ?: PersonDirection.TO_GIVE
        dialogBinding.actvPersonDirection.setText(selectedDirection.displayLabel, false)
        dialogBinding.actvPersonDirection.setOnItemClickListener { _, _, position, _ ->
            selectedDirection = directions[position]
        }

        if (existingEntry != null) {
            dialogBinding.etPersonName.setText(existingEntry.personName)
            dialogBinding.etPersonAmount.setText(AmountFormatter.formatInputString(existingEntry.amount))
            dialogBinding.etPersonNote.setText(existingEntry.note)
        }

        val dialogTitle = if (existingEntry == null) R.string.add_person else R.string.edit_person

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(dialogTitle)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = dialogBinding.etPersonName.text?.toString()?.trim().orEmpty()
                val rawAmount = dialogBinding.etPersonAmount.text?.toString().orEmpty()
                val note = dialogBinding.etPersonNote.text?.toString()?.trim().orEmpty()

                var hasError = false
                if (name.isEmpty()) {
                    dialogBinding.tilPersonName.error = "Person name is required"
                    hasError = true
                } else {
                    dialogBinding.tilPersonName.error = null
                }

                val parsedAmount = AmountFormatter.parseAndValidate(rawAmount)
                if (parsedAmount is AmountFormatter.ValidationResult.Invalid) {
                    dialogBinding.tilPersonAmount.error = parsedAmount.reason
                    hasError = true
                } else {
                    dialogBinding.tilPersonAmount.error = null
                }

                if (hasError) return@setOnClickListener

                val amount = (parsedAmount as AmountFormatter.ValidationResult.Valid).amount
                val profile = repository.getActiveProfile()

                if (existingEntry == null) {
                    repository.insertPersonEntry(
                        PersonLedgerEntry(
                            userId = profile.id,
                            personName = name,
                            direction = selectedDirection,
                            amount = amount,
                            note = note
                        )
                    )
                } else {
                    repository.updatePersonEntry(
                        existingEntry.copy(
                            personName = name,
                            direction = selectedDirection,
                            amount = amount,
                            note = note
                        )
                    )
                }

                refreshData()
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun confirmDelete(entry: PersonLedgerEntry) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm_delete_title)
            .setMessage("Remove ${entry.personName} from the list?")
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                repository.deletePersonEntry(entry.id)
                refreshData()
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
