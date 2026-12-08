package com.personalvault.app.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.personalvault.app.app.navigation.VaultNavHost
import com.personalvault.app.app.theme.PersonalVaultTheme
import com.personalvault.app.core.designsystem.VaultAtmosphereBackground
import com.personalvault.app.core.platform.SecureWindowController
import com.personalvault.app.core.security.VaultSessionState
import com.personalvault.app.domain.model.AppThemeMode
import com.personalvault.app.domain.model.SecurityPreferences
import kotlinx.coroutines.delay

/**
 * Single activity hosting the Compose UI, window security flags, and auto-lock lifecycle hooks.
 */
class MainActivity : FragmentActivity() {

    private lateinit var container: AppContainer

    @Volatile
    private var currentPreferences: SecurityPreferences = SecurityPreferences()

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF &&
                ::container.isInitialized &&
                currentPreferences.appLockEnabled
            ) {
                container.vaultSessionManager.onScreenOff()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        container = (application as PersonalVaultApp).container
        SecureWindowController.applyRecentAppsProtection(this, protect = true)
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))

        setContent {
            val preferencesState by container.preferencesRepository.preferences
                .collectAsStateWithLifecycle(initialValue = null)
            val sessionState by container.vaultSessionManager.sessionState
                .collectAsStateWithLifecycle()

            val preferences = preferencesState
            if (preferences == null) {
                PersonalVaultTheme {
                    VaultAtmosphereBackground {}
                }
                return@setContent
            }

            val isDark = preferences.themeMode == AppThemeMode.DARK

            LaunchedEffect(isDark) {
                val style = if (isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LaunchedEffect(preferences) {
                currentPreferences = preferences
                SecureWindowController.applyRecentAppsProtection(
                    activity = this@MainActivity,
                    protect = preferences.protectRecentApps
                )
            }

            LaunchedEffect(sessionState, preferences.appLockEnabled) {
                if (sessionState != VaultSessionState.UNLOCKED &&
                    !preferences.appLockEnabled &&
                    !container.deviceVaultBootstrapUseCase.hasLegacyPasswordOnlyVault()
                ) {
                    container.deviceVaultBootstrapUseCase.unlockOrInitializeDeviceVault()
                }
            }

            LaunchedEffect(sessionState, preferences.appLockEnabled, preferences.autoLockTimeoutSeconds) {
                while (sessionState == VaultSessionState.UNLOCKED && preferences.appLockEnabled) {
                    delay(INACTIVITY_POLL_INTERVAL_MS)
                    container.vaultSessionManager.checkInactivityTimeout(
                        preferences.autoLockTimeoutSeconds
                    )
                }
            }

            PersonalVaultTheme(themeMode = preferences.themeMode) {
                VaultNavHost(
                    container = container,
                    sessionState = sessionState
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (::container.isInitialized && currentPreferences.appLockEnabled) {
            container.vaultSessionManager.onAppForegrounded(
                currentPreferences.backgroundLockTimeoutSeconds
            )
        }
    }

    override fun onStop() {
        super.onStop()
        if (::container.isInitialized && currentPreferences.appLockEnabled) {
            container.vaultSessionManager.onAppBackgrounded()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (::container.isInitialized && ev?.action == MotionEvent.ACTION_DOWN) {
            container.vaultSessionManager.onUserInteraction()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenOffReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver was not registered.
        }
        super.onDestroy()
    }

    companion object {
        private const val INACTIVITY_POLL_INTERVAL_MS = 5_000L
    }
}
