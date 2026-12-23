package com.graduation.expenseledger.ui.people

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
    private val onDeleteClick: (PersonLedgerEntry) -> Unit
) : RecyclerView.Adapter<PersonAdapter.PersonViewHolder>() {

    private var entries: List<PersonLedgerEntry> = emptyList()
    private var currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL
    private val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    fun submitData(newEntries: List<PersonLedgerEntry>, currency: String) {
        entries = newEntries
        currencySymbol = currency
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
            binding.tvPersonName.text = entry.personName
            val dateText = dateFormatter.format(Date(entry.timestampMillis))
            val tag = if (entry.direction == PersonDirection.TO_GIVE) "To Give" else "To Receive"
            binding.tvPersonMeta.text = "$tag • $dateText"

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

            binding.root.setOnClickListener { onItemClick(entry) }
            binding.btnDeletePerson.setOnClickListener { onDeleteClick(entry) }
        }
    }
}
