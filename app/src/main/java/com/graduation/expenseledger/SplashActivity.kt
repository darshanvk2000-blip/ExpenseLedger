package com.graduation.expenseledger

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.appcompat.app.AppCompatActivity
import com.graduation.expenseledger.data.LedgerRepository
import com.graduation.expenseledger.databinding.ActivitySplashBinding
import com.graduation.expenseledger.util.ThemeManager

/**
 * Opening screen showcasing the app logo with a smooth spring entrance animation
 * before transitioning cleanly into [MainActivity].
 */
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding
    private val handler = Handler(Looper.getMainLooper())
    private var launchedMain = false

    private val launchMainRunnable = Runnable {
        if (!launchedMain && !isFinishing) {
            launchedMain = true
            startActivity(Intent(this, MainActivity::class.java))
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.activity_fade_in, R.anim.activity_fade_out)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val profile = LedgerRepository(this).getActiveProfile()
        setTheme(ThemeManager.styleForTheme(profile.themeKey))
        super.onCreate(savedInstanceState)

        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        playLogoEntranceAnimation()
        handler.postDelayed(launchMainRunnable, SPLASH_DURATION_MS)
    }

    private fun playLogoEntranceAnimation() {
        binding.ivSplashLogo.scaleX = 0.72f
        binding.ivSplashLogo.scaleY = 0.72f
        binding.ivSplashLogo.alpha = 0.4f

        binding.ivSplashLogo.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(480L)
            .setInterpolator(OvershootInterpolator(1.2f))
            .start()

        binding.tvSplashTitle.translationY = 14f
        binding.tvSplashTitle.animate()
            .alpha(1f)
            .translationY(0f)
            .setStartDelay(180L)
            .setDuration(360L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(launchMainRunnable)
    }

    companion object {
        private const val SPLASH_DURATION_MS = 850L
    }
}
