package com.personal.LessScreen.core.worker

import android.content.Context
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.personal.LessScreen.LessScreenApp
import com.personal.LessScreen.core.usage.AppUsageStats
import com.personal.LessScreen.data.local.entity.DailyUsageLogEntity
import com.personal.LessScreen.domain.gamification.AppLimitOutcome
import com.personal.LessScreen.domain.gamification.DailyEvaluationInput
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * Idempotent nightly WorkManager job (target 23:55 local time + morning catch-up)
 * that snapshots per-app daily usage and computes XP & streak updates atomically.
 */
class DailySummaryWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as LessScreenApp).container

        // Never crash or reset the user's streak if Usage Access was revoked.
        if (!container.permissionHelper.hasUsageStatsPermission()) {
            return Result.success()
        }

        val targetDate = inputData.getString(KEY_TARGET_DATE_ISO)
            ?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() }
            ?: LocalDate.now()
        val dateIso = targetDate.toString()

        val xpDao = container.database.dailyXpRecordDao()
        if (xpDao.getByDate(dateIso) != null) {
            // Already rolled over for this date — strictly idempotent.
            return Result.success()
        }

        val usageMap = container.usageTracker.getUsageForDate(targetDate)
        val enabledRules = container.database.restrictedAppDao()
            .getAll()
            .filter { it.isEnabled }
        val rulesByPkg = enabledRules.associateBy { it.packageName }

        val dailyGoalMinutes = container.preferencesManager.dailyGoalMinutes.first()
        val beastSessionsCompleted = container.preferencesManager
            .getCompletedBeastModeSessionsForDate(dateIso)
        val previousRecord = xpDao.getByDate(targetDate.minusDays(1).toString())
        val previousStreak = previousRecord?.streakAfterDay ?: 0

        val totalScreenTimeMs = usageMap.values.sumOf { it.foregroundTimeMs }
        val appOutcomes = enabledRules.map { rule ->
            val stats = usageMap[rule.packageName] ?: AppUsageStats(rule.packageName)
            val underTime = rule.dailyLimitMinutes == null ||
                stats.foregroundTimeMs <= rule.dailyLimitMinutes * 60_000L
            val underOpens = rule.maxDailyOpens == null ||
                stats.openCount <= rule.maxDailyOpens
            AppLimitOutcome(
                packageName = rule.packageName,
                metLimit = underTime && underOpens,
            )
        }
        val outcomeByPkg = appOutcomes.associateBy { it.packageName }

        val allPackages = (usageMap.keys + rulesByPkg.keys).distinct()
        val logEntities = allPackages.map { pkg ->
            val stats = usageMap[pkg] ?: AppUsageStats(pkg)
            val rule = rulesByPkg[pkg]
            DailyUsageLogEntity(
                dateIso = dateIso,
                packageName = pkg,
                foregroundTimeMs = stats.foregroundTimeMs,
                openCount = stats.openCount,
                dailyLimitMinutesSnapshot = rule?.dailyLimitMinutes,
                metLimit = outcomeByPkg[pkg]?.metLimit ?: true,
            )
        }

        val xpRecord = container.gamificationManager.buildDailyXpRecord(
            DailyEvaluationInput(
                dateIso = dateIso,
                totalScreenTimeMs = totalScreenTimeMs,
                dailyGoalMinutes = dailyGoalMinutes,
                restrictedAppResults = appOutcomes,
                beastModeSessionsCompleted = beastSessionsCompleted,
                previousStreak = previousStreak,
            )
        )

        container.database.withTransaction {
            if (xpDao.getByDate(dateIso) == null) {
                container.database.dailyUsageLogDao().upsertAll(logEntities)
                xpDao.upsert(xpRecord)
            }
        }
        container.preferencesManager.setLastRolloverDateIso(dateIso)

        return Result.success()
    }

    companion object {
        const val KEY_TARGET_DATE_ISO = "target_date_iso"
    }
}
