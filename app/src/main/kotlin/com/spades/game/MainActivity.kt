package com.spades.game

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spades.game.data.LocalMatchStateRepository
import com.spades.game.data.LocalProfileRepository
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val localSoundManager = SoundManager(applicationContext)
        soundManager = localSoundManager
        val profileRepository = LocalProfileRepository(applicationContext)
        val matchStateRepository = LocalMatchStateRepository(applicationContext)
        val tokenStore = SecureTokenStore(applicationContext)
        val matchClient = OkHttpOnlineMatchClient().also { onlineClient = it }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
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
                            onlineMatchClient = matchClient,
                            onlineCredentialStore = tokenStore,
                            initialScreen = AppScreen.WELCOME
                        )
                    )
                    activeViewModel = gameViewModel
                    dispatchInviteIntent(intent, gameViewModel)
                    SpadesTableScreen(
                        viewModel = gameViewModel,
                        soundManager = localSoundManager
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

    override fun onStart() {
        super.onStart()
        activeViewModel?.onAppForegrounded()
    }

    override fun onStop() {
        activeViewModel?.saveActiveMatchIfInProgress()
        super.onStop()
    }

    override fun onDestroy() {
        activeViewModel?.saveActiveMatchIfInProgress()
        super.onDestroy()
        onlineClient?.disconnect()
        soundManager?.release()
        soundManager = null
    }
}
