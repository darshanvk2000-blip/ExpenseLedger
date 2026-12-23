package com.graduation.expenseledger.ui.chart

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.graduation.expenseledger.R
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.databinding.FragmentSummaryBinding
import com.graduation.expenseledger.util.AmountFormatter
import java.math.BigDecimal

/**
 * Third ledger portion: Pie Chart displaying Total Expenses and Total Revenue
 * on the basis of BOTH percentage and exact total amount.
 */
class SummaryFragment : Fragment() {

    private var _binding: FragmentSummaryBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: LedgerRepository

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSummaryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = LedgerRepository(requireContext())
        refreshData()
    }

    override fun onResume() {
        super.onResume()
        refreshData()
    }

    fun refreshData() {
        if (_binding == null || !isAdded) return

        val profile = repository.getActiveProfile()
        val currency = profile.currencySymbol
        val summary = repository.getSummary(profile.id)

        binding.pieChartView.setData(
            expensePercent = summary.expensePercentage,
            revenuePercent = summary.revenuePercentage,
            hasData = summary.hasData
        )
        binding.tvChartEmptyHint.visibility = if (summary.hasData) View.GONE else View.VISIBLE

        binding.tvExpensePercent.text = AmountFormatter.formatPercentage(summary.expensePercentage)
        binding.tvExpenseTotal.text = AmountFormatter.formatAmount(summary.totalExpenses, currency)
        binding.tvExpenseCount.text = formatEntryCount(summary.expenseCount)

        binding.tvRevenuePercent.text = AmountFormatter.formatPercentage(summary.revenuePercentage)
        binding.tvRevenueTotal.text = AmountFormatter.formatAmount(summary.totalRevenue, currency)
        binding.tvRevenueCount.text = formatEntryCount(summary.revenueCount)

        binding.tvNetBalance.text = AmountFormatter.formatAmount(
            amount = summary.netBalance,
            currencySymbol = currency,
            showSign = true
        )
        val balanceColor = when {
            summary.netBalance.compareTo(BigDecimal.ZERO) > 0 ->
                ContextCompat.getColor(requireContext(), R.color.revenue_accent)
            summary.netBalance.compareTo(BigDecimal.ZERO) < 0 ->
                ContextCompat.getColor(requireContext(), R.color.expense_accent)
            else ->
                com.graduation.expenseledger.util.ThemeManager.resolveColor(
                    requireContext(),
                    R.attr.appTextPrimary
                )
        }
        binding.tvNetBalance.setTextColor(balanceColor)

        binding.tvCombinedTotal.text = AmountFormatter.formatAmount(summary.grandTotal, currency)

        val growthPoints = repository.getGrowthSeries(profile.id)
        binding.growthGraphView.setData(growthPoints, currency)
        val totalEntries = summary.expenseCount + summary.revenueCount
        binding.tvGrowthSummary.text = if (totalEntries == 0) {
            "0 entries plotted"
        } else {
            "$totalEntries cumulative steps • X: ${AmountFormatter.formatAmount(summary.totalExpenses, currency)} • Y: ${AmountFormatter.formatAmount(summary.totalRevenue, currency)}"
        }
    }

    private fun formatEntryCount(count: Int): String {
        return if (count == 1) "1 entry" else "$count entries"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
