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
    private var currentQuote: Quote? = null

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
    }

    override fun onStart() {
        super.onStart()
        // Silently refresh the quote in the background every time the user accesses the app:
        // 1) Immediately show a fresh random quote from the 100k metadata archive / cached store.
        // 2) Quietly download fresh quotes from the internet in the background and display one
        //    if available — with zero refresh buttons, dialogs, or notifications exposed to the user.
        refreshQuoteSilentlyInBackground()
    }

    private fun setupTopHeader() {
        updateTopRightPanelUi()

        // Only the profile row is interactive; the quote view is strictly read-only.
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
            R.id.nav_people -> com.graduation.expenseledger.ui.people.PeopleFragment()
            R.id.nav_analytics -> SummaryFragment()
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
            R.id.nav_people -> getString(R.string.nav_people)
            R.id.nav_analytics -> getString(R.string.nav_analytics)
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

    private fun refreshQuoteSilentlyInBackground() {
        val previousText = currentQuote?.text
        quoteExecutor.execute {
            // Silently download a fresh quote from the internet first; if offline or unavailable,
            // seamlessly pick a random quote from the 100,000 packaged metadata archive / local cache.
            val selectedQuote = quoteRepository.syncLiveQuotesFromInternet(excludeText = previousText)
                ?: quoteRepository.getRandomQuote(excludeText = previousText)

            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    currentQuote = selectedQuote
                    binding.tvTopRightQuote.text = selectedQuote.formattedCompact()
                }
            }
        }
    }

    private fun refreshActiveFragment() {
        when (val current = supportFragmentManager.findFragmentById(R.id.fragmentContainer)) {
            is LedgerFragment -> current.refreshData()
            is com.graduation.expenseledger.ui.people.PeopleFragment -> current.refreshData()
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
