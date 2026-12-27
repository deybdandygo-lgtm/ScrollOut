package com.personal.LessScreen.data.repository

import android.graphics.drawable.Drawable
import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.data.local.LessScreenDatabase
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import com.personal.LessScreen.data.preferences.PreferencesManager
import com.personal.LessScreen.domain.gamification.GamificationManager
import com.personal.LessScreen.domain.gamification.LevelProgress
import com.personal.LessScreen.domain.gamification.StreakAndLevelSummary
import com.personal.LessScreen.domain.gamification.XpCalculator
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

data class AppUsageProgressUi(
    val packageName: String,
    val appLabel: String,
    val icon: Drawable?,
    val foregroundTimeMs: Long,
    val usedMinutes: Int,
    val dailyLimitMinutes: Int?,
    val perOpenLimitMinutes: Int?,
    val opensToday: Int,
    val maxDailyOpens: Int?,
    val blockInBeastMode: Boolean,
    val timeProgressFraction: Float,
    val opensProgressFraction: Float,
    val maxProgressFraction: Float,
    val isOverLimit: Boolean,
)

data class DashboardData(
    val totalScreenTimeMs: Long = 0L,
    val dailyGoalMinutes: Int = PreferencesManager.DEFAULT_DAILY_GOAL_MINUTES,
    val goalProgressFraction: Float = 0f,
    val currentStreak: Int = 0,
    val levelProgress: LevelProgress = XpCalculator.calculateLevelProgress(0),
    val yesterdayReview: DailyXpRecordEntity? = null,
    val appProgressList: List<AppUsageProgressUi> = emptyList(),
)

class StatsRepository(
    private val database: LessScreenDatabase,
    private val preferencesManager: PreferencesManager,
    private val gamificationManager: GamificationManager,
) {

    fun observeDashboardData(
        todayUsageFlow: Flow<Map<String, AppUsageStats>>,
        installedAppsFlow: Flow<List<InstalledAppInfo>>,
    ): Flow<DashboardData> {
        val coreInputs = combine(
            todayUsageFlow,
            installedAppsFlow,
            database.restrictedAppDao().observeAll(),
            preferencesManager.dailyGoalMinutes,
        ) { usageMap, installedApps, restrictedEntities, goalMinutes ->
            CoreInputs(usageMap, installedApps, restrictedEntities, goalMinutes)
        }

        return combine(
            coreInputs,
            database.dailyXpRecordDao().observeLatest(),
            database.dailyXpRecordDao().observeTotalXp(),
        ) { inputs, latestXpRecord, totalXp ->
            val today = LocalDate.now()
            val yesterdayIso = today.minusDays(1).toString()
            val todayIso = today.toString()

            val totalScreenTimeMs = inputs.usageMap.values.sumOf { it.foregroundTimeMs }
            val goalMs = (inputs.dailyGoalMinutes.coerceAtLeast(1) * 60_000L).toFloat()
            val goalFraction = (totalScreenTimeMs.toFloat() / goalMs).coerceIn(0f, 1.5f)

            val currentStreak = if (
                latestXpRecord != null &&
                (latestXpRecord.dateIso == yesterdayIso || latestXpRecord.dateIso == todayIso)
            ) {
                latestXpRecord.streakAfterDay
            } else {
                0
            }

            val yesterdayReview = latestXpRecord?.takeIf {
                it.dateIso == yesterdayIso && !it.reviewDismissed
            }

            val installedByPkg = inputs.installedApps.associateBy { it.packageName }
            val enabledRestricted = inputs.restrictedEntities.filter { it.isEnabled }
            val restrictedByPkg = enabledRestricted.associateBy { it.packageName }

            val trackedPackages = (restrictedByPkg.keys + inputs.usageMap.keys)
                .distinct()
                .filter { pkg -> pkg in restrictedByPkg || pkg in installedByPkg }

            val appRows = trackedPackages.map { pkg ->
                val installed = installedByPkg[pkg]
                val rule = restrictedByPkg[pkg]
                val stats = inputs.usageMap[pkg]
                val fgMs = stats?.foregroundTimeMs ?: 0L
                val usedMinutes = (fgMs / 60_000L).toInt()
                val opensToday = stats?.openCount ?: 0

                val timeLimit = rule?.dailyLimitMinutes
                val openLimit = rule?.maxDailyOpens

                val timeFraction = if (timeLimit != null) {
                    if (timeLimit <= 0) 1f else (fgMs.toFloat() / (timeLimit * 60_000f))
                } else {
                    0f
                }
                val opensFraction = if (openLimit != null) {
                    if (openLimit <= 0) 1f else (opensToday.toFloat() / openLimit.toFloat())
                } else {
                    0f
                }
                val overTime = timeLimit != null && fgMs >= timeLimit * 60_000L
                val overOpens = openLimit != null && opensToday > openLimit

                AppUsageProgressUi(
                    packageName = pkg,
                    appLabel = rule?.appLabel ?: installed?.appLabel ?: pkg,
                    icon = installed?.icon,
                    foregroundTimeMs = fgMs,
                    usedMinutes = usedMinutes,
                    dailyLimitMinutes = timeLimit,
                    perOpenLimitMinutes = rule?.perOpenLimitMinutes,
                    opensToday = opensToday,
                    maxDailyOpens = openLimit,
                    blockInBeastMode = rule?.blockInBeastMode == true,
                    timeProgressFraction = timeFraction.coerceIn(0f, 1f),
                    opensProgressFraction = opensFraction.coerceIn(0f, 1f),
                    maxProgressFraction = maxOf(timeFraction, opensFraction).coerceIn(0f, 1.5f),
                    isOverLimit = overTime || overOpens,
                )
            }.sortedWith(
                compareByDescending<AppUsageProgressUi> {
                    it.dailyLimitMinutes != null ||
                        it.maxDailyOpens != null ||
                        it.perOpenLimitMinutes != null
                }
                    .thenByDescending { it.maxProgressFraction }
                    .thenByDescending { it.foregroundTimeMs }
            )

            DashboardData(
                totalScreenTimeMs = totalScreenTimeMs,
                dailyGoalMinutes = inputs.dailyGoalMinutes,
                goalProgressFraction = goalFraction,
                currentStreak = currentStreak,
                levelProgress = gamificationManager.computeLevelProgress(totalXp),
                yesterdayReview = yesterdayReview,
                appProgressList = appRows,
            )
        }
    }

    suspend fun getCurrentStreakAndLevel(): StreakAndLevelSummary {
        val xpDao = database.dailyXpRecordDao()
        val latest = xpDao.observeLatest().first()
        val totalXp = xpDao.observeTotalXp().first()
        val today = LocalDate.now()
        val streak = if (
            latest != null &&
            (latest.dateIso == today.minusDays(1).toString() || latest.dateIso == today.toString())
        ) {
            latest.streakAfterDay
        } else {
            0
        }
        return StreakAndLevelSummary(
            currentStreak = streak,
            levelProgress = gamificationManager.computeLevelProgress(totalXp),
        )
    }

    suspend fun dismissYesterdayReview(dateIso: String) {
        database.dailyXpRecordDao().markReviewDismissed(dateIso)
    }

    suspend fun updateDailyGoalMinutes(minutes: Int) {
        preferencesManager.setDailyGoalMinutes(minutes)
    }

    private data class CoreInputs(
        val usageMap: Map<String, AppUsageStats>,
        val installedApps: List<InstalledAppInfo>,
        val restrictedEntities: List<com.personal.LessScreen.data.local.entity.RestrictedAppEntity>,
        val dailyGoalMinutes: Int,
    )
}
