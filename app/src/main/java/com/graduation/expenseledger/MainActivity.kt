package com.graduation.expenseledger

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.graduation.expenseledger.config.PanelColorOption
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.data.QuoteRepository
import com.graduation.expenseledger.databinding.ActivityMainBinding
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.model.Quote
import com.graduation.expenseledger.ui.chart.SummaryFragment
import com.graduation.expenseledger.ui.ledger.LedgerFragment
import com.graduation.expenseledger.ui.profile.ProfileDialogHelper
import com.graduation.expenseledger.ui.quote.QuoteDialogHelper
import com.graduation.expenseledger.util.AvatarStorage
import com.graduation.expenseledger.util.ThemeManager
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: LedgerRepository
    private lateinit var quoteRepository: QuoteRepository
    private val quoteExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var selectedTabId: Int = R.id.nav_expenses
    private var pendingImageCallback: ((Uri?) -> Unit)? = null
    private var currentQuote: Quote = QuoteRepository.FALLBACK_QUOTE
    private var hasSyncedLiveOnce: Boolean = false

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        pendingImageCallback?.invoke(uri)
        pendingImageCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        repository = LedgerRepository(this)
        quoteRepository = QuoteRepository(this)

        val activeProfile = repository.getActiveProfile()
        setTheme(ThemeManager.styleForTheme(activeProfile.themeKey))

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupTopHeader()
        setupBottomNavigation()

        selectedTabId = savedInstanceState?.getInt(STATE_SELECTED_TAB, R.id.nav_expenses)
            ?: R.id.nav_expenses

        if (savedInstanceState == null) {
            showTab(selectedTabId)
        } else {
            updateSectionTitle(selectedTabId)
        }
        binding.bottomNavigation.selectedItemId = selectedTabId

        // Show an immediate quote while loading a random quote from the 100k metadata archive
        renderCurrentQuote()
    }

    override fun onStart() {
        super.onStart()
        // Refresh with a random motivational quote whenever the user accesses the app
        loadRandomQuoteAsync()
        if (!hasSyncedLiveOnce) {
            hasSyncedLiveOnce = true
            quoteExecutor.execute {
                quoteRepository.syncLiveQuotesFromInternet()
            }
        }
    }

    private fun setupTopHeader() {
        updateTopRightPanelUi()

        binding.layoutTopRightProfile.setOnClickListener {
            ProfileDialogHelper.show(
                context = this,
                repository = repository,
                onRequestImagePick = { callback ->
                    pendingImageCallback = callback
                    pickImageLauncher.launch("image/*")
                },
                onProfileUpdated = { themeChanged ->
                    if (themeChanged) {
                        recreate()
                    } else {
                        updateTopRightPanelUi()
                        refreshActiveFragment()
                    }
                }
            )
        }

        binding.tvTopRightQuote.setOnClickListener {
            QuoteDialogHelper.show(
                context = this,
                currentQuote = currentQuote,
                quoteRepository = quoteRepository,
                executor = quoteExecutor,
                runOnUiThread = { runnable -> runOnUiThread(runnable) },
                onQuoteChanged = { updated ->
                    currentQuote = updated
                    renderCurrentQuote()
                }
            )
        }
    }

    private fun setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            if (item.itemId != selectedTabId || supportFragmentManager.findFragmentById(R.id.fragmentContainer) == null) {
                selectedTabId = item.itemId
                showTab(selectedTabId)
            }
            true
        }
    }

    private fun showTab(tabId: Int) {
        val fragment: Fragment = when (tabId) {
            R.id.nav_expenses -> LedgerFragment.newInstance(LedgerType.EXPENSE)
            R.id.nav_revenue -> LedgerFragment.newInstance(LedgerType.REVENUE)
            R.id.nav_chart -> SummaryFragment()
            else -> LedgerFragment.newInstance(LedgerType.EXPENSE)
        }

        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()

        updateSectionTitle(tabId)
    }

    private fun updateSectionTitle(tabId: Int) {
        binding.tvScreenTitle.text = when (tabId) {
            R.id.nav_expenses -> getString(R.string.nav_expenses)
            R.id.nav_revenue -> getString(R.string.nav_revenue)
            R.id.nav_chart -> getString(R.string.nav_chart)
            else -> getString(R.string.app_name)
        }
    }

    private fun updateTopRightPanelUi() {
        val profile = repository.getActiveProfile()
        val panelColor = PanelColorOption.fromKey(profile.panelColorKey)

        // Apply independent colours to the distinct top-right profile + quote card
        val bgColor = Color.parseColor(panelColor.bgColorHex)
        val strokeColor = Color.parseColor(panelColor.strokeColorHex)
        val nameColor = Color.parseColor(panelColor.nameColorHex)
        val quoteColor = Color.parseColor(panelColor.quoteColorHex)

        binding.cardTopRightPanel.setCardBackgroundColor(bgColor)
        binding.cardTopRightPanel.strokeColor = strokeColor
        binding.viewTopRightDivider.setBackgroundColor(strokeColor)
        binding.tvTopRightUserName.setTextColor(nameColor)
        binding.tvTopRightQuote.setTextColor(quoteColor)

        // Always show user name alongside the profile picture in the top-right corner
        binding.tvTopRightUserName.text = profile.displayName.ifBlank { "Default User" }

        val sizePx = (30 * resources.displayMetrics.density).toInt().coerceAtLeast(60)
        val bitmap = AvatarStorage.loadCircularBitmap(profile.avatarPath, sizePx)
        if (bitmap != null) {
            binding.ivToolbarAvatar.setPadding(0, 0, 0, 0)
            binding.ivToolbarAvatar.clearColorFilter()
            binding.ivToolbarAvatar.imageTintList = null
            binding.ivToolbarAvatar.setImageBitmap(bitmap)
        } else {
            val pad = (4 * resources.displayMetrics.density).toInt()
            binding.ivToolbarAvatar.setPadding(pad, pad, pad, pad)
            binding.ivToolbarAvatar.setImageResource(R.drawable.ic_profile)
            binding.ivToolbarAvatar.setColorFilter(nameColor)
        }
    }

    private fun loadRandomQuoteAsync() {
        quoteExecutor.execute {
            val quote = quoteRepository.getRandomQuote()
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    currentQuote = quote
                    renderCurrentQuote()
                }
            }
        }
    }

    private fun renderCurrentQuote() {
        binding.tvTopRightQuote.text = currentQuote.formattedCompact()
    }

    private fun refreshActiveFragment() {
        when (val current = supportFragmentManager.findFragmentById(R.id.fragmentContainer)) {
            is LedgerFragment -> current.refreshData()
            is SummaryFragment -> current.refreshData()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SELECTED_TAB, selectedTabId)
    }

    override fun onDestroy() {
        super.onDestroy()
        quoteExecutor.shutdownNow()
    }

    companion object {
        private const val STATE_SELECTED_TAB = "state_selected_tab"
    }
}
