package com.graduation.expenseledger.ui.ledger

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.graduation.expenseledger.R
import com.graduation.expenseledger.config.AppConfig
import com.graduation.expenseledger.databinding.ItemLedgerEntryBinding
import com.graduation.expenseledger.model.LedgerEntry
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.util.AmountFormatter
import com.graduation.expenseledger.util.BillStorage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LedgerAdapter(
    private val onItemClick: (LedgerEntry) -> Unit,
    private val onReceiptClick: (LedgerEntry) -> Unit,
    private val onDeleteClick: (LedgerEntry) -> Unit
) : RecyclerView.Adapter<LedgerAdapter.EntryViewHolder>() {

    private var entries: List<LedgerEntry> = emptyList()
    private var currencySymbol: String = AppConfig.DEFAULT_CURRENCY_SYMBOL
    private var lastAnimatedPosition: Int = -1
    private val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    fun submitData(newEntries: List<LedgerEntry>, currency: String) {
        entries = newEntries
        currencySymbol = currency
        lastAnimatedPosition = -1
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EntryViewHolder {
        val binding = ItemLedgerEntryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return EntryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: EntryViewHolder, position: Int) {
        holder.bind(entries[position])
        if (position > lastAnimatedPosition && position < 10) {
            lastAnimatedPosition = position
            holder.itemView.alpha = 0f
            holder.itemView.translationY = 18f
            holder.itemView.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay((position * 30L).coerceAtMost(210L))
                .setDuration(220L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        } else {
            holder.itemView.alpha = 1f
            holder.itemView.translationY = 0f
        }
    }

    override fun getItemCount(): Int = entries.size

    inner class EntryViewHolder(
        private val binding: ItemLedgerEntryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: LedgerEntry) {
            binding.tvEntryTitle.text = entry.title
            val formattedDate = dateFormatter.format(Date(entry.timestampMillis))
            binding.tvEntrySubtitle.text = "${entry.category} • $formattedDate"

            if (entry.note.isNotBlank()) {
                binding.tvEntryNote.visibility = View.VISIBLE
                binding.tvEntryNote.text = entry.note
            } else {
                binding.tvEntryNote.visibility = View.GONE
            }

            binding.tvEntryAmount.text = AmountFormatter.formatAmount(entry.amount, currencySymbol)
            val colorRes = if (entry.type == LedgerType.EXPENSE) {
                R.color.expense_accent
            } else {
                R.color.revenue_accent
            }
            val resolvedColor = ContextCompat.getColor(binding.root.context, colorRes)
            binding.tvEntryAmount.setTextColor(resolvedColor)
            binding.viewEntryAccent.setBackgroundColor(resolvedColor)

            val thumbBitmap = BillStorage.loadScaledBitmap(entry.receiptPath, 120)
            if (thumbBitmap != null) {
                binding.ivReceiptThumb.visibility = View.VISIBLE
                binding.ivReceiptThumb.setImageBitmap(thumbBitmap)
                binding.ivReceiptThumb.setOnClickListener { onReceiptClick(entry) }
            } else {
                binding.ivReceiptThumb.visibility = View.GONE
                binding.ivReceiptThumb.setImageDrawable(null)
            }

            binding.root.setOnClickListener { onItemClick(entry) }
            binding.btnDelete.setOnClickListener { onDeleteClick(entry) }
        }
    }
}
