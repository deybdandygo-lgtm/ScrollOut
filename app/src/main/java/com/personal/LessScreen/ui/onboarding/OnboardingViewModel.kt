package com.personal.LessScreen.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.personal.LessScreen.core.permissions.PermissionHelper
import com.personal.LessScreen.core.permissions.PermissionState
import kotlinx.coroutines.flow.StateFlow

class OnboardingViewModel(
    private val permissionHelper: PermissionHelper,
) : ViewModel() {

    val permissionState: StateFlow<PermissionState> = permissionHelper.state

    fun refreshPermissions() {
        permissionHelper.refresh()
    }

    fun createUsageAccessIntent() = permissionHelper.createUsageAccessSettingsIntent()
    fun createUsageAccessFallbackIntent() = permissionHelper.createUsageAccessFallbackIntent()
    fun createAccessibilityIntent() = permissionHelper.createAccessibilitySettingsIntent()
    fun createOverlayIntent() = permissionHelper.createOverlaySettingsIntent()
    fun createNotificationSettingsIntent() = permissionHelper.createNotificationSettingsIntent()
    fun createAppDetailsSettingsIntent() = permissionHelper.createAppDetailsSettingsIntent()

    companion object {
        fun factory(permissionHelper: PermissionHelper): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return OnboardingViewModel(permissionHelper) as T
                }
            }
    }
}
