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
import com.graduation.expenseledger.ui.people.PeopleFragment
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
            showTab(selectedTabId, animate = false)
        }
        binding.bottomNavigation.selectedItemId = selectedTabId
    }

    override fun onStart() {
        super.onStart()
        refreshQuoteSilentlyInBackground()
    }

    private fun setupTopHeader() {
        updateTopRightPanelUi()

        // Clicking profile avatar opens Profile dialog showing user name and appearance controls
        binding.ivToolbarAvatar.setOnClickListener {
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

    private fun showTab(tabId: Int, animate: Boolean = true) {
        val fragment: Fragment = when (tabId) {
            R.id.nav_expenses -> LedgerFragment.newInstance(LedgerType.EXPENSE)
            R.id.nav_revenue -> LedgerFragment.newInstance(LedgerType.REVENUE)
            R.id.nav_people -> PeopleFragment()
            R.id.nav_analytics -> SummaryFragment()
            else -> LedgerFragment.newInstance(LedgerType.EXPENSE)
        }

        val tx = supportFragmentManager.beginTransaction()
        if (animate) {
            tx.setCustomAnimations(
                R.anim.fragment_slide_fade_in,
                R.anim.fragment_slide_fade_out
            )
        }
        tx.replace(R.id.fragmentContainer, fragment).commit()
    }

    private fun updateTopRightPanelUi() {
        val profile = repository.getActiveProfile()
        val panelColor = PanelColorOption.fromKey(profile.panelColorKey)

        val bgColor = Color.parseColor(panelColor.bgColorHex)
        val strokeColor = Color.parseColor(panelColor.strokeColorHex)
        val nameColor = Color.parseColor(panelColor.nameColorHex)
        val quoteColor = Color.parseColor(panelColor.quoteColorHex)

        binding.cardTopRightPanel.setCardBackgroundColor(bgColor)
        binding.cardTopRightPanel.strokeColor = strokeColor
        binding.tvTopRightQuote.setTextColor(quoteColor)

        val sizePx = (32 * resources.displayMetrics.density).toInt().coerceAtLeast(64)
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
            val selectedQuote = quoteRepository.syncLiveQuotesFromInternet(excludeText = previousText)
                ?: quoteRepository.getRandomQuote(excludeText = previousText)

            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    currentQuote = selectedQuote
                    binding.tvTopRightQuote.animate().cancel()
                    binding.tvTopRightQuote.alpha = 0f
                    binding.tvTopRightQuote.text = selectedQuote.formattedCompact()
                    binding.tvTopRightQuote.animate()
                        .alpha(1f)
                        .setDuration(260L)
                        .start()
                }
            }
        }
    }

    private fun refreshActiveFragment() {
        when (val current = supportFragmentManager.findFragmentById(R.id.fragmentContainer)) {
            is LedgerFragment -> current.refreshData()
            is PeopleFragment -> current.refreshData()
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
