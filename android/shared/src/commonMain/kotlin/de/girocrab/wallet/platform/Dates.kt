package de.girocrab.wallet.platform

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

// The java.time operations the app uses, on top of kotlinx-datetime. Month arithmetic
// clamps to the last day of the month in both libraries. DatesTest compares them.

fun today(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

fun LocalDate.plusDays(n: Long): LocalDate = plus(n, DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Long): LocalDate = plus(-n, DateTimeUnit.DAY)
fun LocalDate.plusWeeks(n: Long): LocalDate = plus(n, DateTimeUnit.WEEK)
fun LocalDate.minusWeeks(n: Long): LocalDate = plus(-n, DateTimeUnit.WEEK)
fun LocalDate.plusMonths(n: Long): LocalDate = plus(n, DateTimeUnit.MONTH)
fun LocalDate.minusMonths(n: Long): LocalDate = plus(-n, DateTimeUnit.MONTH)
fun LocalDate.plusYears(n: Long): LocalDate = plus(n, DateTimeUnit.YEAR)
fun LocalDate.minusYears(n: Long): LocalDate = plus(-n, DateTimeUnit.YEAR)

fun LocalDate.isBefore(other: LocalDate): Boolean = this < other
fun LocalDate.isAfter(other: LocalDate): Boolean = this > other

fun LocalDate.withDayOfMonth(day: Int): LocalDate = LocalDate(year, month.number, day)

/** Monday of the same ISO week. */
fun LocalDate.monday(): LocalDate = minusDays((dayOfWeek.isoDayNumber - 1).toLong())

fun daysBetween(from: LocalDate, to: LocalDate): Long = from.daysUntil(to).toLong()

// Material date pickers work with UTC midnight.
fun LocalDate.toUtcMillis(): Long = toEpochDays() * 86_400_000L
fun utcMillisToDate(ms: Long): LocalDate = Instant.fromEpochMilliseconds(ms).toLocalDateTime(TimeZone.UTC).date
fun utcSecondsToDate(seconds: Long): LocalDate = Instant.fromEpochSeconds(seconds).toLocalDateTime(TimeZone.UTC).date
fun localDateTime(epochSeconds: Long): LocalDateTime =
    Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.currentSystemDefault())

fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** English names, as everywhere in the app: `JANUARY` → `Jan`. */
val Month.shortName: String get() = name.take(3).titleCase()
val Month.fullName: String get() = name.titleCase()
val DayOfWeek.shortName: String get() = name.take(3).titleCase()

private fun String.titleCase() = take(1) + drop(1).lowercase()

/**
 * English date formatter for the pattern letters the app uses:
 * `d dd MMM MMMM yy yyyy EEE HH mm`. Everything else is copied.
 */
class DatePattern(private val pattern: String) {
    fun format(date: LocalDate): String = format(date, null)
    fun format(dateTime: LocalDateTime): String = format(dateTime.date, dateTime.time)

    private fun format(date: LocalDate, time: LocalTime?): String = buildString {
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            var n = 1
            while (i + n < pattern.length && pattern[i + n] == c) n++
            append(
                when {
                    c == 'd' -> date.day.toString().padStart(n, '0')
                    c == 'M' && n == 3 -> date.month.shortName
                    c == 'M' && n == 4 -> date.month.fullName
                    c == 'E' && n <= 3 -> date.dayOfWeek.shortName
                    c == 'y' && n == 2 -> (date.year % 100).toString().padStart(2, '0')
                    c == 'y' && n == 4 -> date.year.toString().padStart(4, '0')
                    c == 'H' && time != null -> time.hour.toString().padStart(n, '0')
                    c == 'm' && time != null -> time.minute.toString().padStart(n, '0')
                    c.isLetter() -> error("Unsupported date pattern: $pattern")
                    else -> c.toString().repeat(n)
                },
            )
            i += n
        }
    }
}

fun LocalDate.format(pattern: DatePattern): String = pattern.format(this)
fun LocalDateTime.format(pattern: DatePattern): String = pattern.format(this)
