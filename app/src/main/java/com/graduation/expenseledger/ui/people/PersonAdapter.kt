package com.graduation.expenseledger.ui.people

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.databinding.ItemPersonEntryBinding
import com.graduation.expenseledger.model.PersonDirection
import com.graduation.expenseledger.model.PersonLedgerEntry
import com.graduation.expenseledger.util.AmountFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PersonAdapter(
    private val onItemClick: (PersonLedgerEntry) -> Unit,
    private val onSettleClick: (PersonLedgerEntry) -> Unit,
    private val onDeleteClick: (PersonLedgerEntry) -> Unit
) : RecyclerView.Adapter<PersonAdapter.PersonViewHolder>() {

    private var entries: List<PersonLedgerEntry> = emptyList()
    private var currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL
    private var showPersonName: Boolean = true
    private val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    fun submitData(
        newEntries: List<PersonLedgerEntry>,
        currency: String,
        showNameOnRows: Boolean
    ) {
        entries = newEntries
        currencySymbol = currency
        showPersonName = showNameOnRows
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PersonViewHolder {
        val binding = ItemPersonEntryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PersonViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PersonViewHolder, position: Int) {
        holder.bind(entries[position])
    }

    override fun getItemCount(): Int = entries.size

    inner class PersonViewHolder(
        private val binding: ItemPersonEntryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: PersonLedgerEntry) {
            val tag = if (entry.direction == PersonDirection.TO_GIVE) "To Give" else "To Receive"
            val dateText = dateFormatter.format(Date(entry.timestampMillis))

            if (showPersonName) {
                binding.tvPersonName.visibility = View.VISIBLE
                binding.tvPersonName.text = entry.personName
                binding.tvPersonMeta.text = "$tag • $dateText"
            } else {
                // Already scoped under this registered person — no need to repeat their name
                binding.tvPersonName.visibility = View.VISIBLE
                binding.tvPersonName.text = tag
                binding.tvPersonMeta.text = dateText
            }

            if (entry.note.isNotBlank()) {
                binding.tvPersonNote.visibility = View.VISIBLE
                binding.tvPersonNote.text = entry.note
            } else {
                binding.tvPersonNote.visibility = View.GONE
            }

            binding.tvPersonAmount.text = AmountFormatter.formatAmount(entry.amount, currencySymbol)
            val colorRes = if (entry.direction == PersonDirection.TO_GIVE) {
                R.color.people_give_accent
            } else {
                R.color.people_receive_accent
            }
            binding.tvPersonAmount.setTextColor(
                ContextCompat.getColor(binding.root.context, colorRes)
            )

            if (entry.isSettled) {
                binding.tvPersonAmount.paintFlags =
                    binding.tvPersonAmount.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                binding.btnSettlePerson.visibility = View.GONE
                binding.tvSettledBadge.visibility = View.VISIBLE
                binding.root.alpha = 0.72f
            } else {
                binding.tvPersonAmount.paintFlags =
                    binding.tvPersonAmount.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                binding.btnSettlePerson.visibility = View.VISIBLE
                binding.tvSettledBadge.visibility = View.GONE
                binding.root.alpha = 1.0f
            }

            binding.root.setOnClickListener {
                if (!entry.isSettled) onItemClick(entry)
            }
            binding.btnSettlePerson.setOnClickListener { onSettleClick(entry) }
            binding.btnDeletePerson.setOnClickListener { onDeleteClick(entry) }
        }
    }
}
