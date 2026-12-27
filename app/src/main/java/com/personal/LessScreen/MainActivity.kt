package com.personal.LessScreen

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.personal.LessScreen.di.AppContainer
import com.personal.LessScreen.ui.navigation.LessScreenNavHost
import com.personal.LessScreen.ui.onboarding.OnboardingScreen
import com.personal.LessScreen.ui.onboarding.OnboardingViewModel
import com.personal.LessScreen.ui.theme.LessScreenTheme
import com.personal.LessScreen.ui.theme.resolveDarkTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LessScreenApp).container

        setContent {
            val themeMode by container.preferencesManager.themeMode.collectAsStateWithLifecycle()
            val isDarkTheme = resolveDarkTheme(
                themeMode = themeMode,
                isSystemDark = isSystemInDarkTheme(),
            )

            DisposableEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
                onDispose {}
            }

            LessScreenTheme(darkTheme = isDarkTheme) {
                LessScreenRoot(container = container)
            }
        }
    }
}

@Composable
private fun LessScreenRoot(container: AppContainer) {
    val permissionState by container.permissionHelper.state.collectAsStateWithLifecycle()
    val onboardingCompleted by container.preferencesManager.onboardingCompleted.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        container.permissionHelper.refresh()
    }

    if (!permissionState.corePermissionsGranted || !onboardingCompleted) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
        ) { innerPadding ->
            val onboardingVm: OnboardingViewModel = viewModel(
                factory = OnboardingViewModel.factory(container.permissionHelper)
            )
            OnboardingScreen(
                viewModel = onboardingVm,
                onContinue = {
                    scope.launch {
                        container.preferencesManager.setOnboardingCompleted(true)
                    }
                },
                modifier = Modifier.padding(innerPadding),
            )
        }
    } else {
        LessScreenNavHost(
            container = container,
            onRequestOnboarding = {
                scope.launch {
                    container.preferencesManager.setOnboardingCompleted(false)
                }
            },
        )
    }
}
