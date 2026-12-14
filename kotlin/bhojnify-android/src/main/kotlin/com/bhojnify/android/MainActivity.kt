package com.bhojnify.android

import android.os.Bundle
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.bhojnify.android.navigation.AppNavigator
import com.bhojnify.android.theme.BhojnifyTheme
import com.bhojnify.android.theme.ThemeMode
import com.bhojnify.android.viewmodel.MessViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.bhojnify.android.utils.CustomerSummaryNotification
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MessViewModel by viewModels()
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = viewModel.refreshToday()
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        CustomerSummaryNotification.ensureChannel(this)
        CustomerSummaryNotification.requestPermissionIfNeeded(this)
        registerReceiver(clockReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }, RECEIVER_NOT_EXPORTED)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state.collect { state ->
                        CustomerSummaryNotification.update(this@MainActivity, state.customers.size, viewModel.today.value)
                    }
                }
                launch {
                    viewModel.today.collect { date ->
                        CustomerSummaryNotification.update(this@MainActivity, viewModel.state.value.customers.size, date)
                    }
                }
            }
        }

        splashScreen.setKeepOnScreenCondition {
            !viewModel.isReady.value
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            var themeMode by remember {
                mutableStateOf(ThemeMode.fromStored(getSharedPreferences("bhojnify_preferences", MODE_PRIVATE).getString("theme_mode", null)))
            }
            BhojnifyTheme(themeMode = themeMode) {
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
        }
    }

    override fun onDestroy() {
        unregisterReceiver(clockReceiver)
        super.onDestroy()
    }
}
