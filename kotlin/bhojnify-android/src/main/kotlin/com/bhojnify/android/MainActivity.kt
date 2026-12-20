package com.bhojnify.android

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import com.bhojnify.android.components.IntroScreen
import com.bhojnify.android.components.LockScreen
import com.bhojnify.android.navigation.AppNavigator
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.theme.ThemeMode
import com.bhojnify.android.viewmodel.MessViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bhojnify.android.utils.AppLock
import com.bhojnify.android.utils.AutoBackup
import com.bhojnify.android.utils.CustomerSummaryNotification
import com.bhojnify.android.utils.DailyAlerts
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import com.bhojnify.core.model.isActiveOn
import com.bhojnify.core.service.DateUtils

// FragmentActivity (a ComponentActivity) is required by BiometricPrompt.
class MainActivity : FragmentActivity() {

    private val viewModel: MessViewModel by viewModels()
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = viewModel.refreshToday()
    }

    // Locked on cold start when a PIN is set, and again after the app sits in the background > 1 minute.
    private var locked by mutableStateOf(false)
    // After the first unlock the app UI stays composed under the lock, so re-locking keeps the owner's place.
    private var unlockedOnce by mutableStateOf(false)
    private var backgroundedAt = 0L
    // Animated brand intro, once per cold start (not on rotation or returning from background).
    private var showIntro by mutableStateOf(false)

    private fun unlock() {
        locked = false
        unlockedOnce = true
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        locked = savedInstanceState?.getBoolean("locked") ?: AppLock.isEnabled(this)
        unlockedOnce = !locked
        showIntro = savedInstanceState == null
        CustomerSummaryNotification.ensureChannel(this)
        CustomerSummaryNotification.requestPermissionIfNeeded(this)
        AutoBackup.schedule(this)
        DailyAlerts.schedule(this)
        registerReceiver(clockReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }, RECEIVER_NOT_EXPORTED)

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { backgroundedAt = System.currentTimeMillis() }
            override fun onStart(owner: LifecycleOwner) {
                if (backgroundedAt > 0 && AppLock.isEnabled(this@MainActivity) &&
                    System.currentTimeMillis() - backgroundedAt > AppLock.RELOCK_AFTER_MS
                ) locked = true
            }
        })

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Count only running subscriptions (joined, not expired) — expired customers stay in the list but aren't active.
                launch {
                    combine(viewModel.state, viewModel.today) { state, date ->
                        state.customers.count { it.isActiveOn(date) } to date
                    }.distinctUntilChanged().collect { (active, date) ->
                        CustomerSummaryNotification.update(
                            this@MainActivity,
                            title = viewModel.t("notificationTitle"),
                            message = viewModel.t("notificationActiveSummary", mapOf("count" to active, "date" to DateUtils.formatDate(date, viewModel.state.value.language)))
                        )
                    }
                }
            }
        }

        splashScreen.setKeepOnScreenCondition {
            !viewModel.isReady.value
        }
        // The animated intro starts as a pixel match of the system splash, so drop the splash instantly;
        // the default fade-out briefly showed the bowl dimming before the intro appeared.
        splashScreen.setOnExitAnimationListener { it.remove() }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            var themeMode by remember {
                mutableStateOf(ThemeMode.fromStored(getSharedPreferences("bhojnify_preferences", MODE_PRIVATE).getString("theme_mode", null)))
            }
            BhojnifyTheme(themeMode = themeMode) {
                Box {
                    // Don't build the app UI underneath a cold-start lock: nothing private renders until unlocked.
                    if (!locked || unlockedOnce) {
                        AppNavigator(
                            viewModel = viewModel,
                            widthSizeClass = windowSizeClass.widthSizeClass,
                            themeMode = themeMode,
                            onThemeModeChange = { selected ->
                                themeMode = selected
                                getSharedPreferences("bhojnify_preferences", MODE_PRIVATE).edit().putString("theme_mode", selected.name).apply()
                            }
                        )
                    }
                    AnimatedVisibility(visible = locked, enter = fadeIn(), exit = fadeOut()) {
                        val useBiometric = AppLock.biometricEnabled(this@MainActivity) && AppLock.biometricAvailable(this@MainActivity)
                        LockScreen(
                            title = viewModel.t("lockTitle"),
                            subtitle = viewModel.t("lockSubtitle"),
                            biometricLabel = viewModel.t("useFingerprint"),
                            forgotLabel = viewModel.t("forgotPin"),
                            forgotTitle = viewModel.t("forgotPin"),
                            forgotDetail = viewModel.t("forgotPinDetail"),
                            passwordLabel = viewModel.t("auditPassword"),
                            confirmLabel = viewModel.t("confirm"),
                            cancelLabel = viewModel.t("cancel"),
                            onBiometric = if (useBiometric) {
                                { AppLock.promptBiometric(this@MainActivity, viewModel.t("lockTitle"), viewModel.t("usePin")) { unlock() } }
                            } else null,
                            onSubmit = { pin ->
                                when (val result = AppLock.verify(this@MainActivity, pin)) {
                                    AppLock.Check.Ok -> { unlock(); null }
                                    is AppLock.Check.Wrong -> viewModel.t("wrongPin", mapOf("left" to result.attemptsLeft))
                                    is AppLock.Check.LockedOut -> viewModel.t("pinLockedOut", mapOf("seconds" to result.seconds))
                                }
                            },
                            onForgot = { password ->
                                if (viewModel.verifyAuditPassword(password)) {
                                    AppLock.disable(this@MainActivity)
                                    unlock()
                                    true
                                } else false
                            }
                        )
                    }
                    AnimatedVisibility(visible = showIntro, enter = fadeIn(), exit = fadeOut()) {
                        IntroScreen(
                            appName = viewModel.t("appName"),
                            tagline = viewModel.t("introTagline"),
                            footer = viewModel.t("introFooter"),
                            onFinished = { showIntro = false }
                        )
                    }
                    val recovery by viewModel.recoveryNotice.collectAsStateWithLifecycle()
                    if (!locked && !showIntro && recovery != null) {
                        AlertDialog(
                            onDismissRequest = viewModel::clearRecoveryNotice,
                            title = { Text(viewModel.t("dataRecoveredTitle")) },
                            text = { Text(viewModel.t(if (recovery!!.contains("restored from backup")) "dataRecoveredDetail" else "dataRecoveryFailedDetail")) },
                            confirmButton = { TextButton(onClick = viewModel::clearRecoveryNotice) { Text(viewModel.t("confirm")) } }
                        )
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("locked", locked)
    }

    override fun onDestroy() {
        unregisterReceiver(clockReceiver)
        super.onDestroy()
    }
}
