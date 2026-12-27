package com.personal.LessScreen.domain.stats

import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.data.local.entity.DailyUsageLogEntity
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsAggregatorTest {

    private val aggregator = StatsAggregator()
    private val today = LocalDate.of(2026, 12, 27)
    private val minMs = 60_000L

    @Test
    fun `daily rollup computes goal delta, restricted opens, peak hour, 24 bars, and app breakdown`() {
        val hourly = MutableList(24) { 0L }.apply {
            this[9] = 20 * minMs
            this[14] = 45 * minMs
            this[21] = 15 * minMs
        }
        val input = StatsAggregationInput(
            today = today,
            currentDailyGoalMinutes = 120,
            todayPerAppUsage = mapOf(
                "com.social.ig" to AppUsageStats("com.social.ig", foregroundTimeMs = 50 * minMs, openCount = 8),
                "com.video.yt" to AppUsageStats("com.video.yt", foregroundTimeMs = 20 * minMs, openCount = 4),
                "com.notes.app" to AppUsageStats("com.notes.app", foregroundTimeMs = 10 * minMs, openCount = 2),
                "com.android.launcher" to AppUsageStats("com.android.launcher", foregroundTimeMs = 99 * minMs, openCount = 50),
            ),
            todayHourlyUsageMs = hourly,
            todayBeastModeSessions = 2,
            roomXpRecords = listOf(
                DailyXpRecordEntity(
                    dateIso = today.minusDays(1).toString(),
                    totalScreenTimeMs = 90 * minMs,
                    dailyGoalMinutes = 120,
                    metScreenTimeGoal = true,
                    restrictedAppsKeptUnderLimit = 2,
                    restrictedAppsTotal = 2,
                    beastModeSessionsCompleted = 1,
                    xpEarned = 150,
                    streakAfterDay = 4,
                )
            ),
            roomUsageLogs = emptyList(),
            osBackfillByDate = emptyMap(),
            appMetadataByPackage = mapOf(
                "com.social.ig" to AppRuleMetadata(
                    packageName = "com.social.ig",
                    appLabel = "Instagram",
                    isRestricted = true,
                    dailyLimitMinutes = 45,
                    maxDailyOpens = 10,
                ),
                "com.video.yt" to AppRuleMetadata(
                    packageName = "com.video.yt",
                    appLabel = "YouTube",
                    isRestricted = true,
                    dailyLimitMinutes = 60,
                    maxDailyOpens = 5,
                ),
                "com.notes.app" to AppRuleMetadata(
                    packageName = "com.notes.app",
                    appLabel = "Notes",
                    isRestricted = false,
                ),
            ),
            excludedPackages = setOf("com.android.launcher"),
        )

        val daily = aggregator.aggregate(input).daily

        assertEquals(80 * minMs, daily.totalScreenTimeMs)
        assertEquals(40 * minMs, daily.timeSavedMs)
        assertEquals(0L, daily.overageMs)
        assertTrue(daily.metGoal)
        assertEquals(12, daily.restrictedAppOpens)
        assertEquals(14, daily.totalAppOpens)
        assertEquals(2, daily.restrictedAppsCount)
        assertEquals(2, daily.beastModeSessionsCompleted)
        assertEquals(4, daily.currentStreak)
        assertEquals(14, daily.peakHourIndex)
        assertEquals(45 * minMs, daily.peakHourUsageMs)
        assertEquals(24, daily.hourlyBars.size)
        assertEquals("Pace: 20m/hr", daily.hourlyReferenceLine.label)

        // App ranking & over-limit flag
        assertEquals(3, daily.appBreakdown.size)
        assertEquals("com.social.ig", daily.appBreakdown[0].packageName)
        assertTrue(daily.appBreakdown[0].isOverLimitToday)
        assertFalse(daily.appBreakdown[1].isOverLimitToday)
        assertFalse(daily.appBreakdown[2].isRestricted)
    }

    @Test
    fun `empty 0-day history returns safe zeros without NaN or divide-by-zero`() {
        val input = StatsAggregationInput(
            today = today,
            currentDailyGoalMinutes = 120,
            todayPerAppUsage = emptyMap(),
            todayHourlyUsageMs = emptyList(),
            todayBeastModeSessions = 0,
            roomXpRecords = emptyList(),
            roomUsageLogs = emptyList(),
            osBackfillByDate = emptyMap(),
            appMetadataByPackage = emptyMap(),
        )

        val bundle = aggregator.aggregate(input)

        assertFalse(bundle.daily.hasAnyUsage)
        assertEquals(0L, bundle.daily.totalScreenTimeMs)
        assertNull(bundle.daily.peakHourIndex)
        assertEquals(24, bundle.daily.hourlyBars.size)
        assertFalse(bundle.daily.goalProgressFraction.isNaN())

        assertFalse(bundle.weekly.hasAnyUsage)
        assertEquals(0, bundle.weekly.trackedDaysCount)
        assertEquals(0L, bundle.weekly.averageDailyScreenTimeMs)
        assertEquals(0f, bundle.weekly.goalConsistencyFraction, 0.0001f)
        assertNull(bundle.weekly.bestDay)
        assertNull(bundle.weekly.heaviestDay)
        assertEquals(7, bundle.weekly.dailyBars.size)
        assertTrue(bundle.weekly.dailyBars.all { it.metGoal == null && it.dataSource == DayDataSource.NO_DATA })

        assertFalse(bundle.monthly.hasAnyUsage)
        assertEquals(0, bundle.monthly.trackedDaysCount)
        assertEquals(30, bundle.monthly.dailyBars.size)
    }

    @Test
    fun `sparse partial week excludes NO_DATA days from averages, goal hits, time saved, and best day`() {
        // Only today and 2 past days have usage; 4 days in the 7-day window are NO_DATA.
        val dMinus1 = today.minusDays(1)
        val dMinus3 = today.minusDays(3)

        val input = StatsAggregationInput(
            today = today,
            currentDailyGoalMinutes = 120,
            todayPerAppUsage = mapOf(
                "com.social.ig" to AppUsageStats("com.social.ig", foregroundTimeMs = 60 * minMs, openCount = 3),
            ),
            todayHourlyUsageMs = List(24) { if (it == 10) 60 * minMs else 0L },
            todayBeastModeSessions = 0,
            roomXpRecords = listOf(
                DailyXpRecordEntity(
                    dateIso = dMinus1.toString(),
                    totalScreenTimeMs = 150 * minMs,
                    dailyGoalMinutes = 120,
                    metScreenTimeGoal = false,
                    restrictedAppsKeptUnderLimit = 0,
                    restrictedAppsTotal = 1,
                    beastModeSessionsCompleted = 1,
                    xpEarned = 40,
                    streakAfterDay = 0,
                ),
            ),
            roomUsageLogs = listOf(
                DailyUsageLogEntity(dMinus1.toString(), "com.social.ig", 150 * minMs, 9, 45, false),
            ),
            osBackfillByDate = mapOf(
                dMinus3 to mapOf("com.video.yt" to 90 * minMs),
            ),
            appMetadataByPackage = emptyMap(),
        )

        val weekly = aggregator.aggregate(input).weekly

        assertEquals(7, weekly.dailyBars.size)
        assertEquals(3, weekly.trackedDaysCount)
        assertEquals(1, weekly.roomSnapshotDaysCount)
        assertEquals(1, weekly.osBackfillDaysCount)

        // Total = 60 + 150 + 90 = 300m across 3 tracked days -> avg = 100m
        assertEquals(300 * minMs, weekly.totalScreenTimeMs)
        assertEquals(100 * minMs, weekly.averageDailyScreenTimeMs)

        // Cumulative goal across 3 tracked days = 360m -> net saved = 60m
        assertEquals(360 * minMs, weekly.cumulativeGoalMs)
        assertEquals(60 * minMs, weekly.netTimeSavedMs)
        // Goal hit on today (60<=120) and dMinus3 (90<=120) -> 2 / 3
        assertEquals(2, weekly.goalHitDays)
        assertEquals(2f / 3f, weekly.goalConsistencyFraction, 0.001f)

        // Best day must be today (60m), NOT a NO_DATA day with 0m!
        assertNotNull(weekly.bestDay)
        assertEquals(today, weekly.bestDay?.date)
        assertEquals(60 * minMs, weekly.bestDay?.screenTimeMs)

        // Heaviest day must be dMinus1 (150m)
        assertEquals(dMinus1, weekly.heaviestDay?.date)
        assertEquals(150 * minMs, weekly.heaviestDay?.screenTimeMs)
    }

    @Test
    fun `merges live today, room snapshots, and OS backfill without double counting today`() {
        val dMinus1 = today.minusDays(1)
        val dMinus2 = today.minusDays(2)

        val input = StatsAggregationInput(
            today = today,
            currentDailyGoalMinutes = 120,
            todayPerAppUsage = mapOf(
                "com.social.ig" to AppUsageStats("com.social.ig", foregroundTimeMs = 45 * minMs, openCount = 4),
            ),
            todayHourlyUsageMs = List(24) { if (it == 12) 45 * minMs else 0L },
            todayBeastModeSessions = 1,
            roomXpRecords = listOf(
                // Post-23:55 rollover already wrote today's Room snapshot — must NOT double-count today!
                DailyXpRecordEntity(
                    dateIso = today.toString(),
                    totalScreenTimeMs = 45 * minMs,
                    dailyGoalMinutes = 120,
                    metScreenTimeGoal = true,
                    restrictedAppsKeptUnderLimit = 1,
                    restrictedAppsTotal = 1,
                    beastModeSessionsCompleted = 2,
                    xpEarned = 205,
                    streakAfterDay = 3,
                ),
                // Yesterday in Room (should override yesterday's OS backfill)
                DailyXpRecordEntity(
                    dateIso = dMinus1.toString(),
                    totalScreenTimeMs = 80 * minMs,
                    dailyGoalMinutes = 100,
                    metScreenTimeGoal = true,
                    restrictedAppsKeptUnderLimit = 1,
                    restrictedAppsTotal = 1,
                    beastModeSessionsCompleted = 1,
                    xpEarned = 165,
                    streakAfterDay = 2,
                ),
            ),
            roomUsageLogs = listOf(
                DailyUsageLogEntity(today.toString(), "com.social.ig", 45 * minMs, 4, 60, true),
                DailyUsageLogEntity(dMinus1.toString(), "com.social.ig", 80 * minMs, 6, 60, true),
                // Legacy pre-3.2 launcher log that should be excluded
                DailyUsageLogEntity(dMinus1.toString(), "com.android.launcher", 55 * minMs, 40, null, true),
            ),
            osBackfillByDate = mapOf(
                today to mapOf("com.social.ig" to 45 * minMs),
                dMinus1 to mapOf("com.social.ig" to 999 * minMs), // overridden by Room
                dMinus2 to mapOf(
                    "com.video.yt" to 110 * minMs,
                    "com.android.launcher" to 25 * minMs, // excluded
                ),
            ),
            appMetadataByPackage = mapOf(
                "com.social.ig" to AppRuleMetadata("com.social.ig", "Instagram", isRestricted = true, dailyLimitMinutes = 60),
                "com.video.yt" to AppRuleMetadata("com.video.yt", "YouTube", isRestricted = false),
            ),
            excludedPackages = setOf("com.android.launcher"),
        )

        val bundle = aggregator.aggregate(input)

        // Today settled XP & max Beast Mode preserved, screen time & opens NOT doubled
        assertEquals(45 * minMs, bundle.daily.totalScreenTimeMs)
        assertEquals(4, bundle.daily.totalAppOpens)
        assertEquals(205, bundle.daily.todaySettledXp)
        assertEquals(2, bundle.daily.beastModeSessionsCompleted)

        // Weekly: today (45m) + dMinus1 Room (80m) + dMinus2 OS (110m) = 235m
        val weekly = bundle.weekly
        assertEquals(3, weekly.trackedDaysCount)
        assertEquals(235 * minMs, weekly.totalScreenTimeMs)
        assertEquals(370, weekly.xpEarnedInPeriod) // 205 + 165
        assertEquals(3, weekly.beastModeSessionsInPeriod) // 2 + 1
        assertEquals(3, weekly.goalHitDays) // 45<=120, 80<=100, 110<=120
        assertEquals(3, weekly.bestStreakInPeriod)

        // Top apps: Instagram (45 + 80 = 125m, 10 tracked opens) vs YouTube (110m, 0 untracked opens), launcher excluded
        assertEquals(2, weekly.topApps.size)
        val ig = weekly.topApps[0]
        val yt = weekly.topApps[1]
        assertEquals("com.social.ig", ig.packageName)
        assertEquals(125 * minMs, ig.foregroundTimeMs)
        assertEquals(10, ig.openCount)
        assertTrue(ig.hasTrackedOpens)
        assertTrue(ig.isRestricted)

        assertEquals("com.video.yt", yt.packageName)
        assertEquals(110 * minMs, yt.foregroundTimeMs)
        assertEquals(0, yt.openCount)
        assertFalse(yt.hasTrackedOpens)
        assertFalse(yt.isRestricted)
    }

    @Test
    fun `monthly 30-day rollup computes overage, tie-breaks best and heaviest day, and sets sparse axis labels`() {
        val osBackfill = LinkedHashMap<LocalDate, Map<String, Long>>()
        // Populate 29 past days with 150m each (goal 120m -> 30m overage/day)
        for (offset in 1L..29L) {
            val d = today.minusDays(offset)
            val duration = when (offset) {
                10L -> 60 * minMs // tie for best day with offset 5
                5L -> 60 * minMs
                20L -> 240 * minMs // heaviest day
                else -> 150 * minMs
            }
            osBackfill[d] = mapOf("com.video.yt" to duration)
        }

        val input = StatsAggregationInput(
            today = today,
            currentDailyGoalMinutes = 120,
            todayPerAppUsage = mapOf(
                "com.video.yt" to AppUsageStats("com.video.yt", foregroundTimeMs = 150 * minMs, openCount = 5),
            ),
            todayHourlyUsageMs = List(24) { if (it == 19) 150 * minMs else 0L },
            todayBeastModeSessions = 0,
            roomXpRecords = emptyList(),
            roomUsageLogs = emptyList(),
            osBackfillByDate = osBackfill,
            appMetadataByPackage = emptyMap(),
        )

        val monthly = aggregator.aggregate(input).monthly

        assertEquals(30, monthly.dailyBars.size)
        assertEquals(30, monthly.trackedDaysCount)
        // Best day tie-breaks to more recent date (today - 5)
        assertEquals(today.minusDays(5), monthly.bestDay?.date)
        assertEquals(60 * minMs, monthly.bestDay?.screenTimeMs)
        assertEquals(today.minusDays(20), monthly.heaviestDay?.date)
        assertEquals(240 * minMs, monthly.heaviestDay?.screenTimeMs)

        // 2 days hit goal (offset 5 & 10)
        assertEquals(2, monthly.goalHitDays)
        assertTrue(monthly.netTimeSavedMs < 0L)
        assertTrue(monthly.totalOverageMs > 0L)

        // Axis labels shown only on 0, 5, 10, 15, 20, 25, 29
        val shownIndices = monthly.dailyBars.filter { it.showAxisLabel }.map { it.index }
        assertEquals(listOf(0, 5, 10, 15, 20, 25, 29), shownIndices)
    }

    @Test
    fun `chart scale helper handles hourly pace vs exact goal and safe zero clamping`() {
        val shortGoal = StatsChartScale.computeDailyHourlyReference(45)
        assertTrue(shortGoal.isExactDailyGoal)
        assertEquals(45 * minMs, shortGoal.valueMs)

        val longGoal = StatsChartScale.computeDailyHourlyReference(180)
        assertFalse(longGoal.isExactDailyGoal)
        assertEquals(30 * minMs, longGoal.valueMs)

        assertEquals(15 * minMs, StatsChartScale.computeMaxAxisMs(0L, 0L, isHourly = true))
        assertEquals(30 * minMs, StatsChartScale.computeMaxAxisMs(0L, 0L, isHourly = false))
        assertEquals(0f, StatsChartScale.computeBarFraction(-100L, 0L), 0.0001f)
        assertEquals(1f, StatsChartScale.computeBarFraction(500L, 100L), 0.0001f)
        assertEquals("<1m", StatsChartScale.formatDurationMs(25_000L))
        assertEquals("0m", StatsChartScale.formatDurationMs(0L))
        assertEquals("1h 35m", StatsChartScale.formatDurationMs(95 * minMs))
    }
}
