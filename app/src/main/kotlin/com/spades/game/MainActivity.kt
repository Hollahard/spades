package com.spades.game

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.compositionContext
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spades.game.data.LocalMatchStateRepository
import com.spades.game.data.LocalProfileRepository
import com.spades.game.data.LocalUserPreferencesRepository
import com.spades.game.data.SecureTokenStore
import com.spades.game.network.OkHttpOnlineMatchClient
import com.spades.game.ui.audio.SoundManager
import com.spades.game.ui.screen.SpadesTableScreen
import com.spades.game.ui.theme.EmeraldFeltDark
import com.spades.game.ui.theme.SpadesTheme
import com.spades.game.ui.viewmodel.AppScreen
import com.spades.game.ui.viewmodel.SpadesGameViewModel

class MainActivity : ComponentActivity() {
    private var soundManager: SoundManager? = null
    private var activeViewModel: SpadesGameViewModel? = null
    private var onlineClient: OkHttpOnlineMatchClient? = null
    private val idleHandler = Handler(Looper.getMainLooper())
    private val releaseScreenAwakeRunnable = Runnable {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun refreshScreenAwakeWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        idleHandler.removeCallbacks(releaseScreenAwakeRunnable)
        idleHandler.postDelayed(releaseScreenAwakeRunnable, SCREEN_AWAKE_TIMEOUT_MS)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val localSoundManager = SoundManager(applicationContext)
        soundManager = localSoundManager
        val profileRepository = LocalProfileRepository(applicationContext)
        val matchStateRepository = LocalMatchStateRepository(applicationContext)
        val userPreferencesRepository = LocalUserPreferencesRepository(applicationContext)
        val tokenStore = SecureTokenStore(applicationContext)
        val matchClient = OkHttpOnlineMatchClient().also { onlineClient = it }
        val uiPrefs = getSharedPreferences("spades_ui_prefs", MODE_PRIVATE)
        val initialAnimationsEnabled = uiPrefs.getBoolean("table_animations_enabled", true)
        val appMotionScale = AppMotionDurationScale(initialAnimationsEnabled)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        // Override Compose's MotionDurationScale so in-app card animations run even when
        // Android Developer Options has Animator duration scale set to Off (0x).
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        setContentView(composeView)
        val recomposer = window.decorView.createLifecycleAwareWindowRecomposer(
            coroutineContext = appMotionScale,
            lifecycle = lifecycle
        )
        window.decorView.compositionContext = recomposer
        composeView.compositionContext = recomposer

        composeView.setContent {
            var tableAnimationsEnabled by remember { mutableStateOf(initialAnimationsEnabled) }
            SpadesTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = EmeraldFeltDark
                ) {
                    val gameViewModel: SpadesGameViewModel = viewModel(
                        factory = SpadesGameViewModel.Factory(
                            soundManager = localSoundManager,
                            profileRepository = profileRepository,
                            matchStateRepository = matchStateRepository,
                            userPreferencesRepository = userPreferencesRepository,
                            onlineMatchClient = matchClient,
                            onlineCredentialStore = tokenStore,
                            initialScreen = AppScreen.WELCOME
                        )
                    )
                    activeViewModel = gameViewModel
                    dispatchInviteIntent(intent, gameViewModel)
                    SpadesTableScreen(
                        viewModel = gameViewModel,
                        soundManager = localSoundManager,
                        tableAnimationsEnabled = tableAnimationsEnabled,
                        onToggleTableAnimations = {
                            val next = !tableAnimationsEnabled
                            tableAnimationsEnabled = next
                            appMotionScale.enabled = next
                            uiPrefs.edit { putBoolean("table_animations_enabled", next) }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        activeViewModel?.let { dispatchInviteIntent(intent, it) }
    }

    private fun dispatchInviteIntent(intent: Intent?, vm: SpadesGameViewModel) {
        val data = intent?.data ?: return
        val code = data.getQueryParameter("code") ?: return
        val origin = if (data.scheme == "https" && !data.host.isNullOrBlank()) {
            val portPart = if (data.port > 0) ":${data.port}" else ""
            "https://${data.host}$portPart"
        } else {
            null
        }
        vm.handleInviteDeepLink(code, origin)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        refreshScreenAwakeWindow()
    }

    override fun onResume() {
        super.onResume()
        refreshScreenAwakeWindow()
    }

    override fun onPause() {
        idleHandler.removeCallbacks(releaseScreenAwakeRunnable)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        activeViewModel?.onAppForegrounded()
    }

    override fun onStop() {
        activeViewModel?.saveActiveMatchIfInProgress()
        super.onStop()
    }

    override fun onDestroy() {
        idleHandler.removeCallbacks(releaseScreenAwakeRunnable)
        activeViewModel?.saveActiveMatchIfInProgress()
        super.onDestroy()
        onlineClient?.disconnect()
        soundManager?.release()
        soundManager = null
    }

    private companion object {
        const val SCREEN_AWAKE_TIMEOUT_MS = 5 * 60 * 1000L // Keep screen awake for 5 minutes while playing
    }
}

private class AppMotionDurationScale(
    @Volatile var enabled: Boolean = true
) : MotionDurationScale {
    override val scaleFactor: Float
        get() = if (enabled) 1f else 0f
}
