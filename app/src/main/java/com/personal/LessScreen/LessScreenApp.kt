package com.personal.LessScreen

import android.app.Application
import com.personal.LessScreen.core.worker.DailySummaryScheduler
import com.personal.LessScreen.di.AppContainer
import com.personal.LessScreen.di.DefaultAppContainer
import kotlinx.coroutines.launch

class LessScreenApp : Application() {
    val container: AppContainer by lazy { DefaultAppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.appScope.launch {
            runCatching { container.preferencesManager.finalizeCompletedBeastModeIfNeeded() }
        }
        runCatching { DailySummaryScheduler.scheduleNightlyRollover(this) }
        runCatching { DailySummaryScheduler.ensureMissedRolloverProcessed(this, container) }
    }
}
