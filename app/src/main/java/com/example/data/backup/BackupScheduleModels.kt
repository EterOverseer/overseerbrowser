package com.example.data.backup

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale

enum class BackupScheduleFrequency(val id: String) {
    DAILY("daily"),
    WEEKLY("weekly"),
    MONTHLY("monthly"),
    ;

    companion object {
        fun fromId(raw: String?): BackupScheduleFrequency =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: DAILY
    }
}

/**
 * Pure-Kotlin schedule configuration and date math for automatic backups.
 * - `weekday`: ISO day-of-week 1 (Monday) .. 7 (Sunday)
 * - `monthDay`: 1..31; shorter months automatically clamp to the last day of that month.
 * - `maxCap`: 3..10 (default 3). Counts all backups (auto + manual).
 */
data class BackupScheduleConfig(
    val enabled: Boolean = false,
    val frequency: BackupScheduleFrequency = BackupScheduleFrequency.DAILY,
    val weekday: Int = 1,
    val monthDay: Int = 1,
    val hour: Int = 3,
    val minute: Int = 0,
    val maxCap: Int = DEFAULT_MAX_CAP,
    val profileId: String = BackupProfile.FULL_ID,
    val destinationType: BackupDestinationType = BackupDestinationType.LOCAL,
    val smbServerId: String = "",
) {
    fun normalized(): BackupScheduleConfig = copy(
        weekday = weekday.coerceIn(1, 7),
        monthDay = monthDay.coerceIn(1, 31),
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        maxCap = clampMaxCap(maxCap),
        profileId = profileId.trim().ifBlank { BackupProfile.FULL_ID },
        smbServerId = smbServerId.trim(),
    )

    /**
     * Returns the next scheduled execution time strictly after [nowMs] in [zoneId].
     */
    fun computeNextRunMs(
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val cfg = normalized()
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val time = LocalTime.of(cfg.hour, cfg.minute)
        val today = nowZdt.toLocalDate()

        val nextDateTime: LocalDateTime = when (cfg.frequency) {
            BackupScheduleFrequency.DAILY -> {
                val candidate = LocalDateTime.of(today, time)
                if (candidate.atZone(zoneId).toInstant().toEpochMilli() > nowMs) {
                    candidate
                } else {
                    LocalDateTime.of(today.plusDays(1), time)
                }
            }

            BackupScheduleFrequency.WEEKLY -> {
                val currentDow = today.dayOfWeek.value // 1=Mon..7=Sun
                val daysUntil = (cfg.weekday - currentDow + 7) % 7
                val candidate = LocalDateTime.of(today.plusDays(daysUntil.toLong()), time)
                if (candidate.atZone(zoneId).toInstant().toEpochMilli() > nowMs) {
                    candidate
                } else {
                    LocalDateTime.of(today.plusDays((daysUntil + 7).toLong()), time)
                }
            }

            BackupScheduleFrequency.MONTHLY -> {
                val thisMonth = YearMonth.from(today)
                val dayThisMonth = cfg.monthDay.coerceAtMost(thisMonth.lengthOfMonth())
                val candidate = LocalDateTime.of(thisMonth.atDay(dayThisMonth), time)
                if (candidate.atZone(zoneId).toInstant().toEpochMilli() > nowMs) {
                    candidate
                } else {
                    val nextMonth = thisMonth.plusMonths(1)
                    val dayNextMonth = cfg.monthDay.coerceAtMost(nextMonth.lengthOfMonth())
                    LocalDateTime.of(nextMonth.atDay(dayNextMonth), time)
                }
            }
        }
        return nextDateTime.atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Returns the most recent scheduled execution time at or before [nowMs] in [zoneId].
     * Used for missed-run catch-up and deduplicating runs within the same period.
     */
    fun computeMostRecentDueMs(
        nowMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val cfg = normalized()
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val time = LocalTime.of(cfg.hour, cfg.minute)
        val today = nowZdt.toLocalDate()

        val dueDateTime: LocalDateTime = when (cfg.frequency) {
            BackupScheduleFrequency.DAILY -> {
                val candidate = LocalDateTime.of(today, time)
                if (candidate.atZone(zoneId).toInstant().toEpochMilli() <= nowMs) {
                    candidate
                } else {
                    LocalDateTime.of(today.minusDays(1), time)
                }
            }

            BackupScheduleFrequency.WEEKLY -> {
                val currentDow = today.dayOfWeek.value
                val daysSince = (currentDow - cfg.weekday + 7) % 7
                val candidate = LocalDateTime.of(today.minusDays(daysSince.toLong()), time)
                if (candidate.atZone(zoneId).toInstant().toEpochMilli() <= nowMs) {
                    candidate
                } else {
                    LocalDateTime.of(today.minusDays((daysSince + 7).toLong()), time)
                }
            }

            BackupScheduleFrequency.MONTHLY -> {
                val thisMonth = YearMonth.from(today)
                val dayThisMonth = cfg.monthDay.coerceAtMost(thisMonth.lengthOfMonth())
                val candidate = LocalDateTime.of(thisMonth.atDay(dayThisMonth), time)
                if (candidate.atZone(zoneId).toInstant().toEpochMilli() <= nowMs) {
                    candidate
                } else {
                    val prevMonth = thisMonth.minusMonths(1)
                    val dayPrevMonth = cfg.monthDay.coerceAtMost(prevMonth.lengthOfMonth())
                    LocalDateTime.of(prevMonth.atDay(dayPrevMonth), time)
                }
            }
        }
        return dueDateTime.atZone(zoneId).toInstant().toEpochMilli()
    }

    /**
     * Stable identifier for the schedule period containing [timestampMs] so a scheduled
     * backup never executes twice for the same period.
     */
    fun periodKeyFor(
        timestampMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val date: LocalDate = Instant.ofEpochMilli(timestampMs).atZone(zoneId).toLocalDate()
        return when (normalized().frequency) {
            BackupScheduleFrequency.DAILY ->
                String.format(Locale.US, "D-%04d%02d%02d", date.year, date.monthValue, date.dayOfMonth)

            BackupScheduleFrequency.WEEKLY -> {
                val wf = WeekFields.ISO
                val weekYear = date.get(wf.weekBasedYear())
                val weekNum = date.get(wf.weekOfWeekBasedYear())
                String.format(Locale.US, "W-%04d-%02d", weekYear, weekNum)
            }

            BackupScheduleFrequency.MONTHLY ->
                String.format(Locale.US, "M-%04d%02d", date.year, date.monthValue)
        }
    }

    /**
     * Returns the period key that should be checked for a missed run, or null if no
     * catch-up run is needed right now.
     */
    fun missedPeriodKey(
        nowMs: Long,
        lastRunPeriodKey: String,
        lastRunAtMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String? {
        if (!enabled) return null
        val dueMs = computeMostRecentDueMs(nowMs, zoneId)
        val duePeriodKey = periodKeyFor(dueMs, zoneId)
        if (lastRunPeriodKey == duePeriodKey) return null
        // Never treat a brand-new user enabling the schedule for the first time as "missed"
        // until at least one due time passes after they enabled it (caller stores anchor or lastRunAtMs).
        if (lastRunAtMs > 0L && lastRunAtMs >= dueMs) return null
        return duePeriodKey
    }

    companion object {
        const val MIN_MAX_CAP = 3
        const val DEFAULT_MAX_CAP = 3
        const val MAX_MAX_CAP = 10

        fun clampMaxCap(value: Int): Int = value.coerceIn(MIN_MAX_CAP, MAX_MAX_CAP)
    }
}
