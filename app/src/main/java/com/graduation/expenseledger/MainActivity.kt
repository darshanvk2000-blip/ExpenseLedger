package com.graduation.expenseledger

import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.databinding.ActivityMainBinding
import com.graduation.expenseledger.model.LedgerType
import com.graduation.expenseledger.ui.chart.SummaryFragment
import com.graduation.expenseledger.ui.ledger.LedgerFragment
import com.graduation.expenseledger.ui.profile.ProfileDialogHelper
import com.graduation.expenseledger.util.AvatarStorage
import com.graduation.expenseledger.util.ThemeManager

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repository: LedgerRepository

    private var selectedTabId: Int = R.id.nav_expenses
    private var pendingImageCallback: ((Uri?) -> Unit)? = null

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        pendingImageCallback?.invoke(uri)
        pendingImageCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        repository = LedgerRepository(this)
        val activeProfile = repository.getActiveProfile()
        setTheme(ThemeManager.styleForTheme(activeProfile.themeKey))

        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupBottomNavigation()

        selectedTabId = savedInstanceState?.getInt(STATE_SELECTED_TAB, R.id.nav_expenses)
            ?: R.id.nav_expenses

        if (savedInstanceState == null) {
            showTab(selectedTabId)
        } else {
            updateToolbarTitle(selectedTabId)
        }
        binding.bottomNavigation.selectedItemId = selectedTabId
    }

    private fun setupToolbar() {
        updateToolbarProfileUi()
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
                        updateToolbarProfileUi()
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
            R.id.nav_chart -> SummaryFragment()
            else -> LedgerFragment.newInstance(LedgerType.EXPENSE)
        }

        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()

        updateToolbarTitle(tabId)
    }

    private fun updateToolbarTitle(tabId: Int) {
        binding.topAppBar.title = when (tabId) {
            R.id.nav_expenses -> getString(R.string.nav_expenses)
            R.id.nav_revenue -> getString(R.string.nav_revenue)
            R.id.nav_chart -> getString(R.string.nav_chart)
            else -> getString(R.string.app_name)
        }
    }

    private fun updateToolbarProfileUi() {
        val profile = repository.getActiveProfile()
        binding.topAppBar.subtitle = if (profile.displayName != "Default User") {
            profile.displayName
        } else {
            null
        }

        val sizePx = (36 * resources.displayMetrics.density).toInt().coerceAtLeast(64)
        val bitmap = AvatarStorage.loadCircularBitmap(profile.avatarPath, sizePx)
        if (bitmap != null) {
            binding.ivToolbarAvatar.setPadding(0, 0, 0, 0)
            binding.ivToolbarAvatar.setImageBitmap(bitmap)
        } else {
            val pad = (4 * resources.displayMetrics.density).toInt()
            binding.ivToolbarAvatar.setPadding(pad, pad, pad, pad)
            binding.ivToolbarAvatar.setImageResource(R.drawable.ic_profile)
        }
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

    companion object {
        private const val STATE_SELECTED_TAB = "state_selected_tab"
    }
}
