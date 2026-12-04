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
import com.bhojnify.android.viewmodel.MessViewModel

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
        registerReceiver(clockReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }, RECEIVER_NOT_EXPORTED)

        splashScreen.setKeepOnScreenCondition {
            !viewModel.isReady.value
        }

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            BhojnifyTheme {
                AppNavigator(viewModel = viewModel, widthSizeClass = windowSizeClass.widthSizeClass)
            }
        }
    }

    override fun onDestroy() {
        unregisterReceiver(clockReceiver)
        super.onDestroy()
    }
}
