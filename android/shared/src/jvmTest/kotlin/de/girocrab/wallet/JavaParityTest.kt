package de.girocrab.wallet

import de.girocrab.wallet.platform.*
import java.time.DayOfWeek
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate

/** The multiplatform replacements must give exactly what the Android app showed before. */
class JavaParityTest {
    private val random = Random(20261224)

    @Test
    fun numbersMatchJava() {
        val edge = listOf(0.0, -0.0, 0.005, 0.015, 0.045, 1.005, 2.675, 0.5, 1.5, 9.995, 99.995, 999.95, 0.00005, 1e-9, 1e-5, 1e7, 123456789.125, 1e15, 1e21, -0.004, -0.005)
        val values = edge + List(20_000) { random.nextDouble(-1e6, 1e6) } + List(20_000) { random.nextInt(-9_999_999, 9_999_999) / 1000.0 } + List(5_000) { random.nextDouble(-0.01, 0.01) }
        for (v in values) for (digits in 0..4) {
            assertEquals(String.format(Locale.US, "%.${digits}f", v), formatDecimal(v, digits), "$v with $digits digits")
            assertEquals(String.format(Locale.US, "%+.${digits}f", v), formatDecimal(v, digits, plus = true), "$v signed")
        }
    }

    @Test
    fun datesMatchJava() {
        val patterns = listOf("d MMM", "d MMM yy", "d MMM yyyy", "MMM d", "MMM d, yyyy", "MMMM", "MMMM yyyy", "EEE, d MMM", "dd MMM")
            .map { DatePattern(it) to DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }
        val days = (0..366 * 9).map { java.time.LocalDate.of(2019, 12, 25).plusDays(it.toLong()) }
        for (j in days) {
            val k = LocalDate.parse(j.toString())
            for ((mine, java) in patterns) assertEquals(j.format(java), k.format(mine))
            val n = random.nextLong(0, 40)
            assertEquals(j.plusDays(n), k.plusDays(n).toJavaLocalDate())
            assertEquals(j.minusDays(n), k.minusDays(n).toJavaLocalDate())
            assertEquals(j.plusWeeks(n), k.plusWeeks(n).toJavaLocalDate())
            assertEquals(j.minusWeeks(n), k.minusWeeks(n).toJavaLocalDate())
            assertEquals(j.plusMonths(n), k.plusMonths(n).toJavaLocalDate())
            assertEquals(j.minusMonths(n), k.minusMonths(n).toJavaLocalDate())
            assertEquals(j.plusYears(n), k.plusYears(n).toJavaLocalDate())
            assertEquals(j.minusYears(n), k.minusYears(n).toJavaLocalDate())
            assertEquals(j.withDayOfMonth(28), k.withDayOfMonth(28).toJavaLocalDate())
            assertEquals(j.with(DayOfWeek.MONDAY), k.monday().toJavaLocalDate())
            val ms = j.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            assertEquals(ms, k.toUtcMillis())
            assertEquals(k, utcMillisToDate(ms + random.nextLong(0, 86_400_000)))
            assertEquals(ChronoUnit.DAYS.between(days[0], j), daysBetween(LocalDate.parse(days[0].toString()), k))
        }
    }
}
