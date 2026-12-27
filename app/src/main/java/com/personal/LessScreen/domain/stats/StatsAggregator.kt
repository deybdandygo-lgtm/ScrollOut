package com.personal.LessScreen.domain.stats

import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.data.local.entity.DailyUsageLogEntity
import com.personal.LessScreen.data.local.entity.DailyXpRecordEntity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure Kotlin, JVM-testable aggregator that merges:
 * 1. Live today usage & hourly distribution from [UsageTracker]
 * 2. Persisted Room snapshots ([DailyXpRecordEntity] + [DailyUsageLogEntity])
 * 3. OS [UsageStatsManager] historical backfill for pre-install days
 *
 * Strictly enforces single-source-per-day precedence so today is never double-counted.
 */
class StatsAggregator {

    fun aggregate(input: StatsAggregationInput): StatsBundle {
        val today = input.today
        val safeGoalMinutes = input.currentDailyGoalMinutes.coerceAtLeast(1)

        val filteredTodayUsage = LinkedHashMap<String, AppUsageStats>()
        for ((pkg, stats) in input.todayPerAppUsage) {
            if (pkg in input.excludedPackages) continue
            filteredTodayUsage[pkg] = stats.copy(
                foregroundTimeMs = stats.foregroundTimeMs.coerceAtLeast(0L),
                openCount = stats.openCount.coerceAtLeast(0),
            )
        }

        val normalizedTodayHourly = List(24) { hour ->
            input.todayHourlyUsageMs.getOrNull(hour)?.coerceAtLeast(0L) ?: 0L
        }

        val roomXpByDate = LinkedHashMap<LocalDate, DailyXpRecordEntity>()
        for (record in input.roomXpRecords) {
            val parsed = parseLocalDate(record.dateIso) ?: continue
            if (!parsed.isAfter(today)) {
                roomXpByDate[parsed] = record
            }
        }

        val roomLogsByDate = LinkedHashMap<LocalDate, MutableList<DailyUsageLogEntity>>()
        for (log in input.roomUsageLogs) {
            if (log.packageName in input.excludedPackages) continue
            val parsed = parseLocalDate(log.dateIso) ?: continue
            if (!parsed.isAfter(today)) {
                roomLogsByDate.getOrPut(parsed) { mutableListOf() }.add(log)
            }
        }

        val latestXp = input.latestXpRecord ?: roomXpByDate.values.maxByOrNull { it.dateIso }
        val currentStreak = computeCurrentStreak(today, latestXp)

        val start30 = today.minusDays(29L)
        val dayRecords = LinkedHashMap<LocalDate, CanonicalDayRecord>(30)
        var cursor = start30
        while (!cursor.isAfter(today)) {
            dayRecords[cursor] = buildCanonicalDay(
                date = cursor,
                today = today,
                safeGoalMinutes = safeGoalMinutes,
                filteredTodayUsage = filteredTodayUsage,
                todayBeastModeSessions = input.todayBeastModeSessions.coerceAtLeast(0),
                roomXp = roomXpByDate[cursor],
                roomLogs = roomLogsByDate[cursor].orEmpty(),
                osBackfill = input.osBackfillByDate[cursor].orEmpty(),
                excludedPackages = input.excludedPackages,
            )
            cursor = cursor.plusDays(1L)
        }

        val dailyReport = buildDailyReport(
            today = today,
            safeGoalMinutes = safeGoalMinutes,
            todayRecord = dayRecords.getValue(today),
            filteredTodayUsage = filteredTodayUsage,
            normalizedTodayHourly = normalizedTodayHourly,
            currentStreak = currentStreak,
            appMetadataByPackage = input.appMetadataByPackage,
        )

        val weeklyReport = buildPeriodReport(
            timeframe = StatsTimeframe.WEEKLY,
            today = today,
            safeGoalMinutes = safeGoalMinutes,
            dayRecords = dayRecords,
            roomXpByDate = roomXpByDate,
            currentStreak = currentStreak,
            appMetadataByPackage = input.appMetadataByPackage,
            filteredTodayUsage = filteredTodayUsage,
        )

        val monthlyReport = buildPeriodReport(
            timeframe = StatsTimeframe.MONTHLY,
            today = today,
            safeGoalMinutes = safeGoalMinutes,
            dayRecords = dayRecords,
            roomXpByDate = roomXpByDate,
            currentStreak = currentStreak,
            appMetadataByPackage = input.appMetadataByPackage,
            filteredTodayUsage = filteredTodayUsage,
        )

        return StatsBundle(
            daily = dailyReport,
            weekly = weeklyReport,
            monthly = monthlyReport,
        )
    }

    private fun buildCanonicalDay(
        date: LocalDate,
        today: LocalDate,
        safeGoalMinutes: Int,
        filteredTodayUsage: Map<String, AppUsageStats>,
        todayBeastModeSessions: Int,
        roomXp: DailyXpRecordEntity?,
        roomLogs: List<DailyUsageLogEntity>,
        osBackfill: Map<String, Long>,
        excludedPackages: Set<String>,
    ): CanonicalDayRecord {
        if (date == today) {
            val totalMs = filteredTodayUsage.values.sumOf { it.foregroundTimeMs }
            val totalOpens = filteredTodayUsage.values.sumOf { it.openCount }
            val beastCount = maxOf(
                todayBeastModeSessions,
                roomXp?.beastModeSessionsCompleted?.coerceAtLeast(0) ?: 0,
            )
            val settledXp = roomXp?.xpEarned?.coerceAtLeast(0) ?: 0
            val hasActivity = totalMs > 0L || totalOpens > 0 || beastCount > 0 || roomXp != null
            val source = if (hasActivity) DayDataSource.LIVE_TODAY else DayDataSource.NO_DATA
            val metGoal = totalMs <= safeGoalMinutes * MINUTE_MS
            val apps = filteredTodayUsage.mapValues { (_, stats) ->
                DayAppContribution(
                    foregroundTimeMs = stats.foregroundTimeMs,
                    openCount = stats.openCount,
                    hasTrackedOpens = true,
                )
            }
            return CanonicalDayRecord(
                summary = DayUsageSummary(
                    date = date,
                    screenTimeMs = totalMs,
                    goalMinutes = safeGoalMinutes,
                    metGoal = metGoal,
                    opensCount = totalOpens,
                    hasTrackedOpens = true,
                    xpEarned = settledXp,
                    beastModeSessions = beastCount,
                    dataSource = source,
                ),
                perApp = apps,
            )
        }

        // Priority 1 for past days: Room snapshot (DailyXpRecordEntity and/or DailyUsageLogEntity)
        if (roomXp != null || roomLogs.isNotEmpty()) {
            val goalMins = (roomXp?.dailyGoalMinutes ?: safeGoalMinutes).coerceAtLeast(1)
            val logTotalMs = roomLogs.sumOf { it.foregroundTimeMs.coerceAtLeast(0L) }
            val screenTimeMs = roomXp?.totalScreenTimeMs?.coerceAtLeast(0L) ?: logTotalMs
            val metGoal = roomXp?.metScreenTimeGoal ?: (screenTimeMs <= goalMins * MINUTE_MS)
            val opens = roomLogs.sumOf { it.openCount.coerceAtLeast(0) }
            val hasTrackedOpens = roomLogs.isNotEmpty() || screenTimeMs == 0L
            val xpEarned = roomXp?.xpEarned?.coerceAtLeast(0) ?: 0
            val beastSessions = roomXp?.beastModeSessionsCompleted?.coerceAtLeast(0) ?: 0

            val apps = LinkedHashMap<String, DayAppContribution>(roomLogs.size)
            for (log in roomLogs) {
                val fg = log.foregroundTimeMs.coerceAtLeast(0L)
                val openCount = log.openCount.coerceAtLeast(0)
                if (fg > 0L || openCount > 0) {
                    val existing = apps[log.packageName]
                    apps[log.packageName] = DayAppContribution(
                        foregroundTimeMs = (existing?.foregroundTimeMs ?: 0L) + fg,
                        openCount = (existing?.openCount ?: 0) + openCount,
                        hasTrackedOpens = true,
                    )
                }
            }

            return CanonicalDayRecord(
                summary = DayUsageSummary(
                    date = date,
                    screenTimeMs = screenTimeMs,
                    goalMinutes = goalMins,
                    metGoal = metGoal,
                    opensCount = opens,
                    hasTrackedOpens = hasTrackedOpens,
                    xpEarned = xpEarned,
                    beastModeSessions = beastSessions,
                    dataSource = DayDataSource.ROOM_SNAPSHOT,
                ),
                perApp = apps,
            )
        }

        // Priority 2 for past days: OS UsageStatsManager historical backfill
        val filteredOs = LinkedHashMap<String, Long>()
        var osTotalMs = 0L
        for ((pkg, rawMs) in osBackfill) {
            if (pkg in excludedPackages) continue
            val safeMs = rawMs.coerceAtLeast(0L)
            if (safeMs > 0L) {
                filteredOs[pkg] = safeMs
                osTotalMs += safeMs
            }
        }
        osTotalMs = osTotalMs.coerceAtMost(MAX_DAY_MS)

        if (osTotalMs > 0L) {
            val metGoal = osTotalMs <= safeGoalMinutes * MINUTE_MS
            val apps = filteredOs.mapValues { (_, fgMs) ->
                DayAppContribution(
                    foregroundTimeMs = fgMs,
                    openCount = 0,
                    hasTrackedOpens = false,
                )
            }
            return CanonicalDayRecord(
                summary = DayUsageSummary(
                    date = date,
                    screenTimeMs = osTotalMs,
                    goalMinutes = safeGoalMinutes,
                    metGoal = metGoal,
                    opensCount = 0,
                    hasTrackedOpens = false,
                    xpEarned = 0,
                    beastModeSessions = 0,
                    dataSource = DayDataSource.OS_BACKFILL,
                ),
                perApp = apps,
            )
        }

        // Priority 3: No recorded data
        return CanonicalDayRecord(
            summary = DayUsageSummary(
                date = date,
                screenTimeMs = 0L,
                goalMinutes = safeGoalMinutes,
                metGoal = false,
                opensCount = 0,
                hasTrackedOpens = false,
                xpEarned = 0,
                beastModeSessions = 0,
                dataSource = DayDataSource.NO_DATA,
            ),
            perApp = emptyMap(),
        )
    }

    private fun buildDailyReport(
        today: LocalDate,
        safeGoalMinutes: Int,
        todayRecord: CanonicalDayRecord,
        filteredTodayUsage: Map<String, AppUsageStats>,
        normalizedTodayHourly: List<Long>,
        currentStreak: Int,
        appMetadataByPackage: Map<String, AppRuleMetadata>,
    ): DailyStatsReport {
        val totalMs = todayRecord.summary.screenTimeMs
        val goalMs = safeGoalMinutes * MINUTE_MS
        val netSavedMs = goalMs - totalMs
        val timeSavedMs = netSavedMs.coerceAtLeast(0L)
        val overageMs = (-netSavedMs).coerceAtLeast(0L)
        val metGoal = totalMs <= goalMs
        val goalProgressFraction = (totalMs.toFloat() / goalMs.toFloat()).coerceIn(0f, 1.5f)

        var restrictedOpens = 0
        var totalOpens = 0
        for ((pkg, stats) in filteredTodayUsage) {
            val opens = stats.openCount.coerceAtLeast(0)
            totalOpens += opens
            if (appMetadataByPackage[pkg]?.isRestricted == true) {
                restrictedOpens += opens
            }
        }
        val restrictedAppsCount = appMetadataByPackage.values.count { it.isRestricted }

        var peakHourIdx: Int? = null
        var peakHourMs = 0L
        normalizedTodayHourly.forEachIndexed { hour, ms ->
            if (ms > peakHourMs) {
                peakHourMs = ms
                peakHourIdx = hour
            }
        }

        val hourlyRef = StatsChartScale.computeDailyHourlyReference(safeGoalMinutes)
        val hourlyBars = normalizedTodayHourly.mapIndexed { hour, ms ->
            ChartBarPoint(
                index = hour,
                xLabel = formatHourAxisLabel(hour),
                showAxisLabel = hour % 6 == 0,
                detailTitle = formatHourRangeTitle(hour),
                valueMs = ms,
                goalReferenceMs = hourlyRef.valueMs,
                metGoal = if (ms == 0L) null else ms <= hourlyRef.valueMs,
                dataSource = if (ms > 0L) DayDataSource.LIVE_TODAY else DayDataSource.NO_DATA,
                opensCount = null,
                hasTrackedOpens = false,
            )
        }

        val appBreakdown = rankApps(
            contributions = listOf(todayRecord.perApp),
            totalPeriodMs = totalMs,
            appMetadataByPackage = appMetadataByPackage,
            todayUsage = filteredTodayUsage,
        )

        return DailyStatsReport(
            date = today,
            totalScreenTimeMs = totalMs,
            dailyGoalMinutes = safeGoalMinutes,
            dailyGoalMs = goalMs,
            netTimeSavedMs = netSavedMs,
            timeSavedMs = timeSavedMs,
            overageMs = overageMs,
            metGoal = metGoal,
            goalProgressFraction = goalProgressFraction,
            restrictedAppOpens = restrictedOpens,
            totalAppOpens = totalOpens,
            restrictedAppsCount = restrictedAppsCount,
            beastModeSessionsCompleted = todayRecord.summary.beastModeSessions,
            currentStreak = currentStreak,
            todaySettledXp = todayRecord.summary.xpEarned,
            peakHourIndex = peakHourIdx,
            peakHourUsageMs = peakHourMs,
            hourlyBars = hourlyBars,
            hourlyReferenceLine = hourlyRef,
            appBreakdown = appBreakdown,
            hasAnyUsage = totalMs > 0L || totalOpens > 0 || appBreakdown.isNotEmpty(),
        )
    }

    private fun buildPeriodReport(
        timeframe: StatsTimeframe,
        today: LocalDate,
        safeGoalMinutes: Int,
        dayRecords: Map<LocalDate, CanonicalDayRecord>,
        roomXpByDate: Map<LocalDate, DailyXpRecordEntity>,
        currentStreak: Int,
        appMetadataByPackage: Map<String, AppRuleMetadata>,
        filteredTodayUsage: Map<String, AppUsageStats>,
    ): PeriodStatsReport {
        val windowDays = timeframe.windowDays
        val startDate = today.minusDays(windowDays.toLong() - 1L)

        val windowRecords = ArrayList<CanonicalDayRecord>(windowDays)
        var cursor = startDate
        while (!cursor.isAfter(today)) {
            dayRecords[cursor]?.let { windowRecords.add(it) }
            cursor = cursor.plusDays(1L)
        }

        val summaries = windowRecords.map { it.summary }
        val trackedDays = summaries.filter { it.isTracked }
        val trackedCount = trackedDays.size
        val roomSnapshotCount = trackedDays.count { it.dataSource == DayDataSource.ROOM_SNAPSHOT }
        val osBackfillCount = trackedDays.count { it.dataSource == DayDataSource.OS_BACKFILL }

        val totalMs = trackedDays.sumOf { it.screenTimeMs }
        val avgMs = if (trackedCount > 0) totalMs / trackedCount else 0L
        val cumulativeGoalMs = trackedDays.sumOf { it.goalMinutes.toLong() * MINUTE_MS }
        val netSavedMs = cumulativeGoalMs - totalMs
        val grossSavedMs = trackedDays.sumOf {
            (it.goalMinutes.toLong() * MINUTE_MS - it.screenTimeMs).coerceAtLeast(0L)
        }
        val totalOverageMs = (-netSavedMs).coerceAtLeast(0L)
        val goalHitDays = trackedDays.count { it.metGoal }
        val goalConsistency = if (trackedCount > 0) {
            (goalHitDays.toFloat() / trackedCount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val totalOpens = trackedDays.sumOf { it.opensCount }
        val trackedOpenDays = trackedDays.count { it.hasTrackedOpens }
        val xpEarned = trackedDays.sumOf { it.xpEarned }
        val beastSessions = trackedDays.sumOf { it.beastModeSessions }
        val bestStreak = computeBestStreakInPeriod(summaries, roomXpByDate)

        val bestDay = trackedDays.minWithOrNull(
            compareBy<DayUsageSummary> { it.screenTimeMs }.thenByDescending { it.date }
        )
        val heaviestDay = trackedDays.maxWithOrNull(
            compareBy<DayUsageSummary> { it.screenTimeMs }.thenByDescending { it.date }
        )

        val dailyBars = summaries.mapIndexed { idx, summary ->
            val showLabel = when (timeframe) {
                StatsTimeframe.WEEKLY -> true
                StatsTimeframe.MONTHLY -> idx % 5 == 0 || idx == summaries.lastIndex
                StatsTimeframe.DAILY -> true
            }
            val xLabel = when (timeframe) {
                StatsTimeframe.WEEKLY -> summary.date.format(WEEKLY_AXIS_FMT)
                StatsTimeframe.MONTHLY -> summary.date.format(MONTHLY_AXIS_FMT)
                StatsTimeframe.DAILY -> summary.date.format(WEEKLY_AXIS_FMT)
            }
            val detailBase = summary.date.format(DETAIL_DATE_FMT)
            val detailTitle = if (summary.date == today) "$detailBase (Today)" else detailBase

            ChartBarPoint(
                index = idx,
                xLabel = xLabel,
                showAxisLabel = showLabel,
                detailTitle = detailTitle,
                valueMs = summary.screenTimeMs,
                goalReferenceMs = summary.goalMinutes.toLong() * MINUTE_MS,
                metGoal = if (summary.isTracked) summary.metGoal else null,
                dataSource = summary.dataSource,
                opensCount = if (summary.hasTrackedOpens) summary.opensCount else null,
                hasTrackedOpens = summary.hasTrackedOpens,
            )
        }

        val topApps = rankApps(
            contributions = windowRecords.map { it.perApp },
            totalPeriodMs = totalMs,
            appMetadataByPackage = appMetadataByPackage,
            todayUsage = filteredTodayUsage,
        )

        return PeriodStatsReport(
            timeframe = timeframe,
            startDate = startDate,
            endDate = today,
            windowDays = windowDays,
            trackedDaysCount = trackedCount,
            roomSnapshotDaysCount = roomSnapshotCount,
            osBackfillDaysCount = osBackfillCount,
            totalScreenTimeMs = totalMs,
            averageDailyScreenTimeMs = avgMs,
            currentDailyGoalMinutes = safeGoalMinutes,
            currentDailyGoalMs = safeGoalMinutes * MINUTE_MS,
            cumulativeGoalMs = cumulativeGoalMs,
            netTimeSavedMs = netSavedMs,
            grossTimeSavedUnderGoalMs = grossSavedMs,
            totalOverageMs = totalOverageMs,
            goalHitDays = goalHitDays,
            goalConsistencyFraction = goalConsistency,
            totalOpens = totalOpens,
            trackedOpenDaysCount = trackedOpenDays,
            xpEarnedInPeriod = xpEarned,
            currentStreak = currentStreak,
            bestStreakInPeriod = bestStreak,
            beastModeSessionsInPeriod = beastSessions,
            bestDay = bestDay,
            heaviestDay = heaviestDay,
            dailyBars = dailyBars,
            topApps = topApps,
            hasAnyUsage = trackedCount > 0 && (totalMs > 0L || topApps.isNotEmpty()),
        )
    }

    private fun rankApps(
        contributions: List<Map<String, DayAppContribution>>,
        totalPeriodMs: Long,
        appMetadataByPackage: Map<String, AppRuleMetadata>,
        todayUsage: Map<String, AppUsageStats>,
    ): List<RankedAppUsage> {
        val merged = LinkedHashMap<String, MutableAppAggregate>()
        for (dayMap in contributions) {
            for ((pkg, contrib) in dayMap) {
                val entry = merged.getOrPut(pkg) { MutableAppAggregate() }
                entry.foregroundTimeMs += contrib.foregroundTimeMs.coerceAtLeast(0L)
                entry.openCount += contrib.openCount.coerceAtLeast(0)
                if (contrib.hasTrackedOpens) {
                    entry.hasTrackedOpens = true
                }
            }
        }

        val nonEmpty = merged.entries.filter { (_, agg) ->
            agg.foregroundTimeMs > 0L || agg.openCount > 0
        }
        if (nonEmpty.isEmpty()) return emptyList()

        val maxAppMs = nonEmpty.maxOf { it.value.foregroundTimeMs }.coerceAtLeast(0L)

        return nonEmpty.map { (pkg, agg) ->
            val meta = appMetadataByPackage[pkg]
            val label = meta?.appLabel?.takeIf { it.isNotBlank() } ?: pkg
            val isRestricted = meta?.isRestricted == true
            val todayStats = todayUsage[pkg]
            val overTimeToday = isRestricted &&
                meta?.dailyLimitMinutes != null &&
                (todayStats?.foregroundTimeMs ?: 0L) >= meta.dailyLimitMinutes * MINUTE_MS
            val overOpensToday = isRestricted &&
                meta?.maxDailyOpens != null &&
                (todayStats?.openCount ?: 0) > meta.maxDailyOpens

            val share = if (totalPeriodMs > 0L) {
                (agg.foregroundTimeMs.toFloat() / totalPeriodMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val relTop = if (maxAppMs > 0L) {
                (agg.foregroundTimeMs.toFloat() / maxAppMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            RankedAppUsage(
                packageName = pkg,
                appLabel = label,
                foregroundTimeMs = agg.foregroundTimeMs,
                shareOfPeriodFraction = share,
                relativeToTopAppFraction = relTop,
                openCount = agg.openCount,
                hasTrackedOpens = agg.hasTrackedOpens,
                isRestricted = isRestricted,
                dailyLimitMinutes = if (isRestricted) meta?.dailyLimitMinutes else null,
                maxDailyOpens = if (isRestricted) meta?.maxDailyOpens else null,
                isOverLimitToday = overTimeToday || overOpensToday,
            )
        }.sortedWith(
            compareByDescending<RankedAppUsage> { it.foregroundTimeMs }
                .thenByDescending { it.openCount }
                .thenBy { it.appLabel.lowercase(Locale.ROOT) }
        )
    }

    private fun computeCurrentStreak(
        today: LocalDate,
        latestXp: DailyXpRecordEntity?,
    ): Int {
        if (latestXp == null) return 0
        val todayIso = today.toString()
        val yesterdayIso = today.minusDays(1L).toString()
        return if (latestXp.dateIso == todayIso || latestXp.dateIso == yesterdayIso) {
            latestXp.streakAfterDay.coerceAtLeast(0)
        } else {
            0
        }
    }

    private fun computeBestStreakInPeriod(
        summaries: List<DayUsageSummary>,
        roomXpByDate: Map<LocalDate, DailyXpRecordEntity>,
    ): Int {
        var best = 0
        var running = 0
        for (day in summaries) {
            when (day.dataSource) {
                DayDataSource.NO_DATA -> {
                    running = 0
                }
                DayDataSource.ROOM_SNAPSHOT -> {
                    if (day.metGoal) {
                        val recordedStreak = roomXpByDate[day.date]?.streakAfterDay?.coerceAtLeast(0) ?: 0
                        running = maxOf(running + 1, recordedStreak)
                        if (running > best) best = running
                    } else {
                        running = 0
                    }
                }
                DayDataSource.OS_BACKFILL,
                DayDataSource.LIVE_TODAY -> {
                    if (day.metGoal) {
                        running += 1
                        if (running > best) best = running
                    } else {
                        running = 0
                    }
                }
            }
        }
        return best
    }

    private fun parseLocalDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun formatHourAxisLabel(hour: Int): String = when (hour) {
        0 -> "12a"
        12 -> "12p"
        in 1..11 -> "${hour}a"
        else -> "${hour - 12}p"
    }

    private fun formatHourRangeTitle(hour: Int): String {
        val start = formatClockHour(hour)
        val end = formatClockHour((hour + 1) % 24)
        return "$start – $end"
    }

    private fun formatClockHour(hour: Int): String = when (hour) {
        0 -> "12:00 AM"
        12 -> "12:00 PM"
        in 1..11 -> "$hour:00 AM"
        else -> "${hour - 12}:00 PM"
    }

    private data class DayAppContribution(
        val foregroundTimeMs: Long,
        val openCount: Int,
        val hasTrackedOpens: Boolean,
    )

    private data class CanonicalDayRecord(
        val summary: DayUsageSummary,
        val perApp: Map<String, DayAppContribution>,
    )

    private class MutableAppAggregate(
        var foregroundTimeMs: Long = 0L,
        var openCount: Int = 0,
        var hasTrackedOpens: Boolean = false,
    )

    private companion object {
        const val MINUTE_MS = 60_000L
        const val MAX_DAY_MS = 86_400_000L
        val WEEKLY_AXIS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", Locale.US)
        val MONTHLY_AXIS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        val DETAIL_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    }
}
