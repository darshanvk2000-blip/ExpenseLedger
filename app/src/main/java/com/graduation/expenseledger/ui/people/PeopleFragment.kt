package com.graduation.expenseledger.ui.people

import android.content.ClipData
import android.os.Bundle
import android.view.DragEvent
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.databinding.DialogPersonEntryBinding
import com.graduation.expenseledger.databinding.DialogRegisterPersonBinding
import com.graduation.expenseledger.databinding.FragmentPeopleBinding
import com.graduation.expenseledger.model.PeopleFilterMode
import com.graduation.expenseledger.model.PersonDirection
import com.graduation.expenseledger.model.PersonLedgerEntry
import com.graduation.expenseledger.model.RegisteredPerson
import com.graduation.expenseledger.util.AmountFormatter
import com.graduation.expenseledger.util.MaxDigitsInputFilter
import com.graduation.expenseledger.util.ThemeManager
import com.graduation.expenseledger.util.TwoStepVerificationDialog
import java.math.BigDecimal

/**
 * People section:
 * 1) Register people once via "+ Register".
 * 2) Tap a registered person chip to inspect their pie chart/net balance and add entries
 *    directly under them without re-typing their name.
 * 3) Hold any registered person's name to reveal the bottom-left delete logo and drag & drop
 *    onto it to delete the person (protected by Two-Step Verification).
 * 4) Tap "Settle" on any active entry to confirm and mark it settled.
 */
class PeopleFragment : Fragment() {

    private var _binding: FragmentPeopleBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: LedgerRepository
    private lateinit var adapter: PersonAdapter

    private var registeredPeople: List<RegisteredPerson> = emptyList()
    private var selectedPersonId: Long? = null // null = All registered people
    private var filterMode: PeopleFilterMode = PeopleFilterMode.ACTIVE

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
        setupDeleteDropZone()

        adapter = PersonAdapter(
            onItemClick = { entry -> showAddOrEditEntryDialog(entry) },
            onSettleClick = { entry -> settleEntry(entry) },
            onDeleteClick = { entry -> confirmDelete(entry) }
        )
        binding.rvPeople.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPeople.adapter = adapter

        binding.btnRegisterPerson.setOnClickListener { showRegisterPersonDialog() }
        binding.fabAddPerson.setOnClickListener {
            if (registeredPeople.isEmpty()) {
                showRegisterPersonDialog(openEntryAfterRegister = true)
            } else {
                showAddOrEditEntryDialog(null)
            }
        }

        refreshData()
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    private fun setupFilterDropdown() {
        val modes = PeopleFilterMode.entries
        val filterAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            modes.map { it.displayLabel }
        )
        binding.actvPeopleFilter.setAdapter(filterAdapter)
        binding.actvPeopleFilter.setText(filterMode.displayLabel, false)
        binding.actvPeopleFilter.setOnItemClickListener { _, _, position, _ ->
            filterMode = modes[position]
            refreshData()
        }
    }

    private fun setupDeleteDropZone() {
        binding.deleteDropZone.setOnDragListener { _, event ->
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> true
                DragEvent.ACTION_DRAG_ENTERED -> {
                    binding.ivDeleteDropIcon.animate()
                        .scaleX(1.22f)
                        .scaleY(1.22f)
                        .setDuration(120)
                        .start()
                    binding.deleteDropZone.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    true
                }
                DragEvent.ACTION_DRAG_EXITED -> {
                    binding.ivDeleteDropIcon.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(120)
                        .start()
                    true
                }
                DragEvent.ACTION_DROP -> {
                    val droppedPerson = (event.localState as? RegisteredPerson)
                        ?: event.clipData?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)?.text?.toString()?.toLongOrNull()
                            ?.let { id -> registeredPeople.firstOrNull { it.id == id } }

                    hideDeleteDropZone()
                    if (droppedPerson != null) {
                        confirmDeleteRegisteredPerson(droppedPerson)
                    }
                    true
                }
                DragEvent.ACTION_DRAG_ENDED -> {
                    hideDeleteDropZone()
                    true
                }
                else -> false
            }
        }
    }

    private fun showDeleteDropZone() {
        binding.deleteDropZone.animate().cancel()
        binding.ivDeleteDropIcon.animate().cancel()
        binding.ivDeleteDropIcon.scaleX = 1.0f
        binding.ivDeleteDropIcon.scaleY = 1.0f
        binding.deleteDropZone.visibility = View.VISIBLE
        binding.deleteDropZone.alpha = 0f
        binding.deleteDropZone.scaleX = 0.75f
        binding.deleteDropZone.scaleY = 0.75f
        binding.deleteDropZone.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(160)
            .start()
    }

    private fun hideDeleteDropZone() {
        if (_binding == null) return
        binding.ivDeleteDropIcon.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
        binding.deleteDropZone.animate()
            .alpha(0f)
            .scaleX(0.75f)
            .scaleY(0.75f)
            .setDuration(140)
            .withEndAction {
                if (_binding != null) {
                    binding.deleteDropZone.visibility = View.INVISIBLE
                }
            }
            .start()
    }

    fun refreshData() {
        if (_binding == null || !isAdded) return

        val profile = repository.getActiveProfile()
        val currency = profile.currencySymbol

        registeredPeople = repository.getRegisteredPeople(profile.id)
        if (selectedPersonId != null && registeredPeople.none { it.id == selectedPersonId }) {
            selectedPersonId = null
        }

        renderPeopleChips(currency)

        val selectedPerson = registeredPeople.firstOrNull { it.id == selectedPersonId }
        binding.tvPeopleScopeTitle.text = selectedPerson?.name ?: getString(R.string.people_chart_title)

        val summary = repository.getPersonSummary(profile.id, selectedPersonId)
        val entries = repository.getPersonEntries(profile.id, selectedPersonId, filterMode)

        binding.peoplePieChart.setData(
            expensePercent = summary.toGivePercentage,
            revenuePercent = summary.toReceivePercentage,
            hasData = summary.hasData
        )

        binding.tvToGivePercent.text = AmountFormatter.formatPercentage(summary.toGivePercentage)
        binding.tvToGiveTotal.text = AmountFormatter.formatAmount(summary.totalToGive, currency)

        binding.tvToReceivePercent.text = AmountFormatter.formatPercentage(summary.toReceivePercentage)
        binding.tvToReceiveTotal.text = AmountFormatter.formatAmount(summary.totalToReceive, currency)

        val net = summary.netPersonBalance
        when {
            net.compareTo(BigDecimal.ZERO) > 0 -> {
                binding.tvPeopleNetPosition.text =
                    "Net: You'll receive ${AmountFormatter.formatAmount(net, currency)}"
                binding.tvPeopleNetPosition.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.people_receive_accent)
                )
            }
            net.compareTo(BigDecimal.ZERO) < 0 -> {
                binding.tvPeopleNetPosition.text =
                    "Net: You owe ${AmountFormatter.formatAmount(net.abs(), currency)}"
                binding.tvPeopleNetPosition.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.people_give_accent)
                )
            }
            else -> {
                binding.tvPeopleNetPosition.text = "All settled up"
                binding.tvPeopleNetPosition.setTextColor(
                    ThemeManager.resolveColor(requireContext(), R.attr.appTextSecondary)
                )
            }
        }

        adapter.submitData(
            newEntries = entries,
            currency = currency,
            showNameOnRows = selectedPersonId == null
        )
        binding.tvPeopleEmpty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        binding.rvPeople.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun renderPeopleChips(currency: String) {
        val group = binding.chipGroupPeople
        group.setOnCheckedStateChangeListener(null)
        group.removeAllViews()

        val allChipId = View.generateViewId()
        val allChip = Chip(requireContext()).apply {
            id = allChipId
            text = "All"
            isCheckable = true
            isChecked = selectedPersonId == null
            tag = null
        }
        group.addView(allChip)

        for (person in registeredPeople) {
            val net = person.netBalance
            val suffix = when {
                net.compareTo(BigDecimal.ZERO) > 0 -> " (+${AmountFormatter.formatAmount(net, currency)})"
                net.compareTo(BigDecimal.ZERO) < 0 -> " (-${AmountFormatter.formatAmount(net.abs(), currency)})"
                else -> ""
            }
            val chip = Chip(requireContext()).apply {
                id = View.generateViewId()
                text = "${person.name}$suffix"
                isCheckable = true
                isChecked = selectedPersonId == person.id
                tag = person.id
                setOnLongClickListener { view ->
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    showDeleteDropZone()
                    val clip = ClipData.newPlainText("person_id", person.id.toString())
                    val shadow = View.DragShadowBuilder(view)
                    val started = ViewCompat.startDragAndDrop(view, clip, shadow, person, 0)
                    if (!started) {
                        hideDeleteDropZone()
                    }
                    started
                }
            }
            group.addView(chip)
        }

        group.setOnCheckedStateChangeListener { chipGroup, checkedIds ->
            val checkedId = checkedIds.firstOrNull()
            val chip = if (checkedId != null) chipGroup.findViewById<Chip>(checkedId) else null
            selectedPersonId = chip?.tag as? Long
            refreshData()
        }
    }

    private fun showRegisterPersonDialog(openEntryAfterRegister: Boolean = false) {
        val dialogBinding = DialogRegisterPersonBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.register_person_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = dialogBinding.etRegisterName.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    dialogBinding.tilRegisterName.error = "Name is required"
                    return@setOnClickListener
                }
                val profile = repository.getActiveProfile()
                val person = repository.registerPerson(name, profile.id)
                selectedPersonId = person.id
                refreshData()
                dialog.dismiss()
                if (openEntryAfterRegister) {
                    showAddOrEditEntryDialog(null)
                }
            }
        }
        dialog.show()
    }

    private fun showAddOrEditEntryDialog(existingEntry: PersonLedgerEntry?) {
        val dialogBinding = DialogPersonEntryBinding.inflate(layoutInflater)
        val directions = PersonDirection.entries
        val dirAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_dropdown_item_1line,
            directions.map { it.displayLabel }
        )
        dialogBinding.actvPersonDirection.setAdapter(dirAdapter)
        dialogBinding.etPersonAmount.filters = arrayOf(
            MaxDigitsInputFilter(AppConfig.MAX_INTEGER_DIGITS, AppConfig.MAX_DECIMAL_DIGITS)
        )

        val lockedPerson: RegisteredPerson? = when {
            existingEntry != null -> registeredPeople.firstOrNull { it.id == existingEntry.personId }
                ?: RegisteredPerson(id = existingEntry.personId, name = existingEntry.personName)
            selectedPersonId != null -> registeredPeople.firstOrNull { it.id == selectedPersonId }
            else -> null
        }

        var chosenPerson: RegisteredPerson? = lockedPerson ?: registeredPeople.firstOrNull()

        if (lockedPerson != null) {
            dialogBinding.tilRegisteredPerson.visibility = View.GONE
        } else {
            dialogBinding.tilRegisteredPerson.visibility = View.VISIBLE
            val peopleAdapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_dropdown_item_1line,
                registeredPeople.map { it.name }
            )
            dialogBinding.actvRegisteredPerson.setAdapter(peopleAdapter)
            chosenPerson?.let { dialogBinding.actvRegisteredPerson.setText(it.name, false) }
            dialogBinding.actvRegisteredPerson.setOnItemClickListener { _, _, position, _ ->
                chosenPerson = registeredPeople[position]
            }
        }

        var selectedDirection = existingEntry?.direction ?: PersonDirection.TO_GIVE
        dialogBinding.actvPersonDirection.setText(selectedDirection.displayLabel, false)
        dialogBinding.actvPersonDirection.setOnItemClickListener { _, _, position, _ ->
            selectedDirection = directions[position]
        }

        if (existingEntry != null) {
            dialogBinding.etPersonAmount.setText(AmountFormatter.formatInputString(existingEntry.amount))
            dialogBinding.etPersonNote.setText(existingEntry.note)
        }

        val dialogTitle = when {
            existingEntry != null -> "Edit • ${existingEntry.personName}"
            lockedPerson != null -> "Add under ${lockedPerson.name}"
            else -> getString(R.string.add_person_entry)
        }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(dialogTitle)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_save, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val targetPerson = chosenPerson
                if (targetPerson == null) {
                    dialogBinding.tilRegisteredPerson.error = "Select a person"
                    return@setOnClickListener
                } else {
                    dialogBinding.tilRegisteredPerson.error = null
                }

                val rawAmount = dialogBinding.etPersonAmount.text?.toString().orEmpty()
                val parsedAmount = AmountFormatter.parseAndValidate(rawAmount)
                if (parsedAmount is AmountFormatter.ValidationResult.Invalid) {
                    dialogBinding.tilPersonAmount.error = parsedAmount.reason
                    return@setOnClickListener
                } else {
                    dialogBinding.tilPersonAmount.error = null
                }

                val amount = (parsedAmount as AmountFormatter.ValidationResult.Valid).amount
                val note = dialogBinding.etPersonNote.text?.toString()?.trim().orEmpty()
                val profile = repository.getActiveProfile()

                if (existingEntry == null) {
                    repository.insertPersonEntry(
                        PersonLedgerEntry(
                            userId = profile.id,
                            personId = targetPerson.id,
                            personName = targetPerson.name,
                            direction = selectedDirection,
                            amount = amount,
                            note = note
                        )
                    )
                } else {
                    repository.updatePersonEntry(
                        existingEntry.copy(
                            personId = targetPerson.id,
                            personName = targetPerson.name,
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

    private fun settleEntry(entry: PersonLedgerEntry) {
        val currency = repository.getActiveProfile().currencySymbol
        val formattedAmount = AmountFormatter.formatAmount(entry.amount, currency)
        val message = if (entry.direction == PersonDirection.TO_GIVE) {
            "Mark $formattedAmount to give to ${entry.personName} as settled?"
        } else {
            "Mark $formattedAmount received from ${entry.personName} as settled?"
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm_settle_title)
            .setMessage(message)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_settle) { _, _ ->
                repository.settlePersonEntry(entry.id)
                refreshData()
            }
            .show()
    }

    private fun confirmDeleteRegisteredPerson(person: RegisteredPerson) {
        val profile = repository.getActiveProfile()
        TwoStepVerificationDialog.show(
            context = requireContext(),
            step1Title = getString(R.string.delete_person_title),
            step1Message = "Permanently delete ${person.name} and all transactions recorded under them?",
            finalConfirmLabel = getString(R.string.action_delete)
        ) {
            repository.deleteRegisteredPerson(person.id, profile.id)
            if (selectedPersonId == person.id) {
                selectedPersonId = null
            }
            refreshData()
        }
    }

    private fun confirmDelete(entry: PersonLedgerEntry) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm_delete_title)
            .setMessage(R.string.confirm_delete_message)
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
