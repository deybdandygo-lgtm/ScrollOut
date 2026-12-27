package com.personal.LessScreen.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personal.LessScreen.core.blocker.StrictModeStateProvider
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.lessScreenDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "less_screen_prefs",
)

/**
 * Offline-first Jetpack DataStore manager for app settings, Beast Mode session timestamps,
 * and onboarding/rollover flags.
 */
class PreferencesManager(
    context: Context,
    appScope: CoroutineScope,
) : StrictModeStateProvider {

    private val dataStore = context.applicationContext.lessScreenDataStore

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) {
            emit(emptyPreferences())
        } else {
            throw error
        }
    }

    override val beastModeEndEpochMs: StateFlow<Long> = safeData
        .map { prefs -> prefs[KEY_BEAST_MODE_END_EPOCH_MS] ?: 0L }
        .stateIn(appScope, SharingStarted.Eagerly, 0L)

    val dailyGoalMinutes: Flow<Int> = safeData
        .map { prefs -> prefs[KEY_DAILY_GOAL_MINUTES] ?: DEFAULT_DAILY_GOAL_MINUTES }

    val onboardingCompleted: StateFlow<Boolean> = safeData
        .map { prefs -> prefs[KEY_ONBOARDING_COMPLETED] ?: false }
        .stateIn(appScope, SharingStarted.Eagerly, false)

    val lastRolloverDateIso: Flow<String?> = safeData
        .map { prefs -> prefs[KEY_LAST_ROLLOVER_DATE_ISO] }

    val beastModeSessionsToday: Flow<Pair<String, Int>> = safeData
        .map { prefs ->
            val date = prefs[KEY_BEAST_MODE_SESSIONS_DATE_ISO].orEmpty()
            val count = prefs[KEY_BEAST_MODE_SESSIONS_TODAY] ?: 0
            date to count
        }

    suspend fun startBeastMode(
        durationMinutes: Int,
        nowEpochMs: Long = System.currentTimeMillis(),
        todayIso: String = LocalDate.now().toString(),
    ): Long {
        val clampedMinutes = durationMinutes.coerceIn(1, MAX_BEAST_MODE_MINUTES)
        val candidateEnd = nowEpochMs + clampedMinutes * 60_000L
        var resultingEnd = candidateEnd

        dataStore.edit { prefs ->
            val currentEnd = prefs[KEY_BEAST_MODE_END_EPOCH_MS] ?: 0L
            resultingEnd = maxOf(currentEnd, candidateEnd)
            prefs[KEY_BEAST_MODE_END_EPOCH_MS] = resultingEnd

            val storedDate = prefs[KEY_BEAST_MODE_SESSIONS_DATE_ISO].orEmpty()
            val currentCount = prefs[KEY_BEAST_MODE_SESSIONS_TODAY] ?: 0
            prefs[KEY_BEAST_MODE_SESSIONS_DATE_ISO] = todayIso
            prefs[KEY_BEAST_MODE_SESSIONS_TODAY] = if (storedDate == todayIso) {
                currentCount + 1
            } else {
                1
            }
        }
        return resultingEnd
    }

    suspend fun setDailyGoalMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(MIN_DAILY_GOAL_MINUTES, MAX_DAILY_GOAL_MINUTES)
        dataStore.edit { prefs ->
            prefs[KEY_DAILY_GOAL_MINUTES] = clamped
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setLastRolloverDateIso(dateIso: String) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_ROLLOVER_DATE_ISO] = dateIso
        }
    }

    companion object {
        const val DEFAULT_DAILY_GOAL_MINUTES = 120
        const val MIN_DAILY_GOAL_MINUTES = 15
        const val MAX_DAILY_GOAL_MINUTES = 720
        const val MAX_BEAST_MODE_MINUTES = 720 // 12-hour safety cap

        private val KEY_DAILY_GOAL_MINUTES = intPreferencesKey("daily_goal_minutes")
        private val KEY_BEAST_MODE_END_EPOCH_MS = longPreferencesKey("beast_mode_end_epoch_ms")
        private val KEY_BEAST_MODE_SESSIONS_TODAY = intPreferencesKey("beast_mode_sessions_today")
        private val KEY_BEAST_MODE_SESSIONS_DATE_ISO = stringPreferencesKey("beast_mode_sessions_date_iso")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_LAST_ROLLOVER_DATE_ISO = stringPreferencesKey("last_rollover_date_iso")
    }
}
