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
import com.graduation.expenseledger.model.HealthStatus
import com.graduation.expenseledger.util.AmountFormatter
import com.graduation.expenseledger.util.ThemeManager
import java.math.BigDecimal
import java.util.Locale

/**
 * Analytics screen displaying:
 * 1) Expenses vs Revenue distribution (percentage + exact total amount)
 * 2) Net Balance & Combined Total
 * 3) Monthly Cashflow bar chart + diagnostic insights showing overspent months & top expense drain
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

        binding.tvExpensePercent.text = AmountFormatter.formatPercentage(summary.expensePercentage)
        binding.tvExpenseTotal.text = AmountFormatter.formatAmount(summary.totalExpenses, currency)

        binding.tvRevenuePercent.text = AmountFormatter.formatPercentage(summary.revenuePercentage)
        binding.tvRevenueTotal.text = AmountFormatter.formatAmount(summary.totalRevenue, currency)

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
                ThemeManager.resolveColor(requireContext(), R.attr.appTextPrimary)
        }
        binding.tvNetBalance.setTextColor(balanceColor)
        binding.tvCombinedTotal.text = AmountFormatter.formatAmount(summary.grandTotal, currency)

        // Monthly Cashflow & Overspending Diagnostics
        val diagnostic = repository.getFinancialDiagnostic(profile.id)
        binding.cashflowChartView.setData(diagnostic.monthlyBars, currency)

        if (diagnostic.healthStatus == HealthStatus.NO_DATA) {
            binding.dividerDiagnostics.visibility = View.GONE
            binding.tvHealthStatus.visibility = View.GONE
            binding.tvTopDrain.visibility = View.GONE
            binding.tvOverspentMonth.visibility = View.GONE
            return
        }

        binding.dividerDiagnostics.visibility = View.VISIBLE
        binding.tvHealthStatus.visibility = View.VISIBLE

        when (diagnostic.healthStatus) {
            HealthStatus.DEFICIT -> {
                val deficit = diagnostic.totalExpenses.subtract(diagnostic.totalRevenue)
                val burnStr = String.format(Locale.US, "%.0f%%", diagnostic.burnRatePercent)
                binding.tvHealthStatus.text =
                    "Deficit: Spending exceeds revenue by ${AmountFormatter.formatAmount(deficit, currency)} ($burnStr burn)"
                binding.tvHealthStatus.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.expense_accent)
                )
            }
            HealthStatus.CAUTION -> {
                val burnStr = String.format(Locale.US, "%.1f%%", diagnostic.burnRatePercent)
                binding.tvHealthStatus.text =
                    "Watch out: Spending uses $burnStr of revenue"
                binding.tvHealthStatus.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.people_give_accent)
                )
            }
            HealthStatus.HEALTHY -> {
                val savedPct = (100.0 - diagnostic.burnRatePercent).coerceAtLeast(0.0)
                val savedStr = String.format(Locale.US, "%.1f%%", savedPct)
                binding.tvHealthStatus.text = "Healthy: Saving $savedStr of revenue"
                binding.tvHealthStatus.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.revenue_accent)
                )
            }
            HealthStatus.NO_DATA -> Unit
        }

        val topDrain = diagnostic.topExpenseCategory
        if (topDrain != null) {
            binding.tvTopDrain.visibility = View.VISIBLE
            binding.tvTopDrain.text =
                "Biggest drain: ${topDrain.category} (${AmountFormatter.formatPercentage(topDrain.percentageOfExpenses)} • ${AmountFormatter.formatAmount(topDrain.amount, currency)})"
        } else {
            binding.tvTopDrain.visibility = View.GONE
        }

        val worstMonth = diagnostic.worstDeficitMonth
        if (worstMonth != null) {
            binding.tvOverspentMonth.visibility = View.VISIBLE
            binding.tvOverspentMonth.text =
                "Overspent in ${worstMonth.shortLabel} ${worstMonth.year} (${AmountFormatter.formatAmount(worstMonth.net, currency)})"
        } else {
            binding.tvOverspentMonth.visibility = View.GONE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
