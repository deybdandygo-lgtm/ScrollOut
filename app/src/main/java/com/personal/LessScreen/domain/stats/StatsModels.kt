package com.personal.LessScreen.domain.stats

import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.data.local.entity.DailyUsageLogEntity
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import java.time.LocalDate

enum class StatsTimeframe(
    val label: String,
    val windowDays: Int,
) {
    DAILY("Daily", 1),
    WEEKLY("Weekly", 7),
    MONTHLY("Monthly", 30),
}

enum class DayDataSource {
    LIVE_TODAY,
    ROOM_SNAPSHOT,
    OS_BACKFILL,
    NO_DATA,
}

data class AppRuleMetadata(
    val packageName: String,
    val appLabel: String,
    val isRestricted: Boolean,
    val dailyLimitMinutes: Int? = null,
    val perOpenLimitMinutes: Int? = null,
    val maxDailyOpens: Int? = null,
    val blockInBeastMode: Boolean = false,
)

data class HourlyReferenceLine(
    val valueMs: Long,
    val label: String,
    val isExactDailyGoal: Boolean,
)

data class ChartBarPoint(
    val index: Int,
    val xLabel: String,
    val showAxisLabel: Boolean,
    val detailTitle: String,
    val valueMs: Long,
    val goalReferenceMs: Long?,
    val metGoal: Boolean?,
    val dataSource: DayDataSource,
    val opensCount: Int?,
    val hasTrackedOpens: Boolean,
)

data class DayUsageSummary(
    val date: LocalDate,
    val screenTimeMs: Long,
    val goalMinutes: Int,
    val metGoal: Boolean,
    val opensCount: Int,
    val hasTrackedOpens: Boolean,
    val xpEarned: Int,
    val beastModeSessions: Int,
    val dataSource: DayDataSource,
) {
    val isTracked: Boolean
        get() = dataSource != DayDataSource.NO_DATA
}

data class RankedAppUsage(
    val packageName: String,
    val appLabel: String,
    val foregroundTimeMs: Long,
    val shareOfPeriodFraction: Float,
    val relativeToTopAppFraction: Float,
    val openCount: Int,
    val hasTrackedOpens: Boolean,
    val isRestricted: Boolean,
    val dailyLimitMinutes: Int? = null,
    val maxDailyOpens: Int? = null,
    val isOverLimitToday: Boolean = false,
)

data class DailyStatsReport(
    val date: LocalDate = LocalDate.now(),
    val totalScreenTimeMs: Long = 0L,
    val dailyGoalMinutes: Int = 120,
    val dailyGoalMs: Long = 120 * 60_000L,
    val netTimeSavedMs: Long = 120 * 60_000L,
    val timeSavedMs: Long = 120 * 60_000L,
    val overageMs: Long = 0L,
    val metGoal: Boolean = true,
    val goalProgressFraction: Float = 0f,
    val restrictedAppOpens: Int = 0,
    val totalAppOpens: Int = 0,
    val restrictedAppsCount: Int = 0,
    val beastModeSessionsCompleted: Int = 0,
    val currentStreak: Int = 0,
    val todaySettledXp: Int = 0,
    val peakHourIndex: Int? = null,
    val peakHourUsageMs: Long = 0L,
    val hourlyBars: List<ChartBarPoint> = emptyList(),
    val hourlyReferenceLine: HourlyReferenceLine = StatsChartScale.computeDailyHourlyReference(120),
    val appBreakdown: List<RankedAppUsage> = emptyList(),
    val hasAnyUsage: Boolean = false,
)

data class PeriodStatsReport(
    val timeframe: StatsTimeframe,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val windowDays: Int,
    val trackedDaysCount: Int = 0,
    val roomSnapshotDaysCount: Int = 0,
    val osBackfillDaysCount: Int = 0,
    val totalScreenTimeMs: Long = 0L,
    val averageDailyScreenTimeMs: Long = 0L,
    val currentDailyGoalMinutes: Int = 120,
    val currentDailyGoalMs: Long = 120 * 60_000L,
    val cumulativeGoalMs: Long = 0L,
    val netTimeSavedMs: Long = 0L,
    val grossTimeSavedUnderGoalMs: Long = 0L,
    val totalOverageMs: Long = 0L,
    val goalHitDays: Int = 0,
    val goalConsistencyFraction: Float = 0f,
    val totalOpens: Int = 0,
    val trackedOpenDaysCount: Int = 0,
    val xpEarnedInPeriod: Int = 0,
    val currentStreak: Int = 0,
    val bestStreakInPeriod: Int = 0,
    val beastModeSessionsInPeriod: Int = 0,
    val bestDay: DayUsageSummary? = null,
    val heaviestDay: DayUsageSummary? = null,
    val dailyBars: List<ChartBarPoint> = emptyList(),
    val topApps: List<RankedAppUsage> = emptyList(),
    val hasAnyUsage: Boolean = false,
)

data class StatsAggregationInput(
    val today: LocalDate,
    val currentDailyGoalMinutes: Int,
    val todayPerAppUsage: Map<String, AppUsageStats>,
    val todayHourlyUsageMs: List<Long>,
    val todayBeastModeSessions: Int,
    val roomXpRecords: List<DailyXpRecordEntity>,
    val roomUsageLogs: List<DailyUsageLogEntity>,
    val osBackfillByDate: Map<LocalDate, Map<String, Long>>,
    val appMetadataByPackage: Map<String, AppRuleMetadata>,
    val excludedPackages: Set<String> = emptySet(),
    val latestXpRecord: DailyXpRecordEntity? = null,
)

data class StatsBundle(
    val daily: DailyStatsReport = DailyStatsReport(),
    val weekly: PeriodStatsReport = emptyPeriodReport(StatsTimeframe.WEEKLY),
    val monthly: PeriodStatsReport = emptyPeriodReport(StatsTimeframe.MONTHLY),
) {
    fun forTimeframe(timeframe: StatsTimeframe): PeriodStatsReport? = when (timeframe) {
        StatsTimeframe.DAILY -> null
        StatsTimeframe.WEEKLY -> weekly
        StatsTimeframe.MONTHLY -> monthly
    }

    companion object {
        fun emptyPeriodReport(
            timeframe: StatsTimeframe,
            today: LocalDate = LocalDate.now(),
        ): PeriodStatsReport = PeriodStatsReport(
            timeframe = timeframe,
            startDate = today.minusDays(timeframe.windowDays.toLong() - 1L),
            endDate = today,
            windowDays = timeframe.windowDays,
        )
    }
}
