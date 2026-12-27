package com.personal.LessScreen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.personal.LessScreen.di.AppContainer
import com.personal.LessScreen.ui.apps.AppsScreen
import com.personal.LessScreen.ui.apps.AppsViewModel
import com.personal.LessScreen.ui.onboarding.OnboardingScreen
import com.personal.LessScreen.ui.onboarding.OnboardingViewModel
import com.personal.LessScreen.ui.theme.LessScreenTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LessScreenApp).container

        setContent {
            LessScreenTheme {
                LessScreenPhase2Root(container = container)
            }
        }
    }
}

@Composable
private fun LessScreenPhase2Root(container: AppContainer) {
    val permissionState by container.permissionHelper.state.collectAsStateWithLifecycle()
    val onboardingCompleted by container.preferencesManager.onboardingCompleted.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        container.permissionHelper.refresh()
    }

    if (!permissionState.corePermissionsGranted || !onboardingCompleted) {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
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
        val appsVm: AppsViewModel = viewModel(
            factory = AppsViewModel.factory(
                installedAppsRepository = container.installedAppsRepository,
                blockerRepository = container.blockerRepository,
                usageTracker = container.usageTracker,
                preferencesManager = container.preferencesManager,
                strictModeGuard = container.strictModeGuard,
                blockerHooks = container.blockerHooks,
            )
        )
        AppsScreen(viewModel = appsVm)
    }
}
