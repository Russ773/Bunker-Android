package app.getbunker.rcon.core

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * When a server wipes. Every Rust server wipes on Facepunch's forced wipe (the first Thursday of each month, at the
 * monthly update). Many also wipe on their own schedule, such as every week. Bunker only counts down and warns
 * players; the wipe itself is done by the server host.
 */
@Serializable
data class WipePlan(
    /** [FORCED]: only the monthly forced wipe. [CUSTOM]: your own date (and the forced wipe, whichever is sooner). */
    val mode: String = FORCED,
    /** Your next wipe, for [CUSTOM]. */
    val customMillis: Long = 0,
    /** Repeat your wipe every this many days (7 = weekly, 14 = every two weeks), or 0 for just once. */
    val repeatDays: Int = 0,
    /** Warn players in chat before the wipe: 60, 30, 10, 5 and 1 minutes before. Needs Bunker connected. */
    val warnPlayers: Boolean = false,
) {
    companion object {
        const val FORCED = "forced"
        const val CUSTOM = "custom"
    }
}

object WipeMath {
    /** Facepunch releases the monthly update at 2pm US Eastern time (19:00 UK time in winter). */
    private val FACEPUNCH_ZONE: ZoneId = ZoneId.of("America/New_York")
    private val FORCED_TIME: LocalTime = LocalTime.of(14, 0)

    val WARN_MINUTES = listOf(60, 30, 10, 5, 1)

    /** The next forced wipe after [nowMillis]: the first Thursday of the month at 2pm US Eastern. */
    fun nextForced(nowMillis: Long): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(FACEPUNCH_ZONE)
        fun forcedIn(month: LocalDate): ZonedDateTime =
            month.withDayOfMonth(1).with(TemporalAdjusters.firstInMonth(DayOfWeek.THURSDAY)).atTime(FORCED_TIME).atZone(FACEPUNCH_ZONE)
        val thisMonth = forcedIn(now.toLocalDate())
        val next = if (thisMonth.isAfter(now)) thisMonth else forcedIn(now.toLocalDate().plusMonths(1))
        return next.toInstant().toEpochMilli()
    }

    /** Your own next wipe, rolled forward by the repeat. Null if it was a one-off that has passed, or none is set. */
    fun nextCustom(plan: WipePlan, nowMillis: Long): Long? {
        if (plan.customMillis <= 0) return null
        if (plan.customMillis > nowMillis) return plan.customMillis
        if (plan.repeatDays <= 0) return null
        val step = plan.repeatDays * 86_400_000L
        val periods = (nowMillis - plan.customMillis) / step + 1
        return plan.customMillis + periods * step
    }

    /** The next wipe for [plan], and whether it is the forced one. */
    fun next(plan: WipePlan, nowMillis: Long): Pair<Long, Boolean> {
        val forced = nextForced(nowMillis)
        val custom = if (plan.mode == WipePlan.CUSTOM) nextCustom(plan, nowMillis) else null
        return if (custom != null && custom < forced) custom to false else forced to true
    }

    /**
     * Which warning to send now, if any: the smallest of [WARN_MINUTES] whose time has come and that was not sent yet
     * for this wipe. Sending only the smallest means opening the app 8 minutes before a wipe sends "10 minutes" once,
     * not 60, 30 and 10 together.
     */
    fun warningDue(wipeMillis: Long, nowMillis: Long, alreadySent: Set<Int>): Int? {
        val left = wipeMillis - nowMillis
        if (left <= 0) return null
        val reached = WARN_MINUTES.filter { left <= it * 60_000L }
        val m = reached.minOrNull() ?: return null
        return if (m in alreadySent) null else m
    }

    fun warningText(minutes: Int, forced: Boolean): String =
        "${if (forced) "Forced wipe" else "Server wipe"} in $minutes minute${if (minutes == 1) "" else "s"}!"

    /** "3d 4h", "5h 20m", "12m", for the countdown. */
    fun countdown(millis: Long): String {
        val m = (millis / 60_000).coerceAtLeast(0)
        val d = m / 1440; val h = (m % 1440) / 60; val min = m % 60
        return when { d > 0 -> "${d}d ${h}h"; h > 0 -> "${h}h ${min}m"; else -> "${min}m" }
    }
}
