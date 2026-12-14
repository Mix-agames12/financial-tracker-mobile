package com.mixagames666.trackerrntemp.domain

import com.mixagames666.trackerrntemp.data.Salary
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class RecurrenceTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun weeklyCountsFiveOccurrencesWhenTheMonthHasThem() {
        val r = Recurrence(Frequency.WEEKLY, d("2026-12-03")) // jueves
        assertEquals(4, occurrencesIn(r, YearMonth.of(2027, 1)).size)
        assertEquals(5, occurrencesIn(r, YearMonth.of(2027, 4)).size) // 1, 8, 15, 22 y 29 de abril
        assertEquals(d("2026-11-26"), occurrences(r, d("2026-11-20"), d("2026-11-30")).single()) // también antes del ancla
    }

    @Test
    fun dayThirtyOneFallsOnTheLastValidDay() {
        val r = Recurrence(Frequency.MONTHLY, d("2026-01-31"), day = 31)
        assertEquals(listOf(d("2027-02-28")), occurrencesIn(r, YearMonth.of(2027, 2)))
        assertEquals(listOf(d("2028-02-29")), occurrencesIn(r, YearMonth.of(2028, 2)))
        assertEquals(listOf(d("2027-04-30")), occurrencesIn(r, YearMonth.of(2027, 4)))
    }

    @Test
    fun biweeklyBimonthlyAndYearly() {
        assertEquals(listOf(d("2027-01-08"), d("2027-01-22")), occurrencesIn(Recurrence(Frequency.BIWEEKLY, d("2026-12-25")), YearMonth.of(2027, 1)))
        val bi = Recurrence(Frequency.BIMONTHLY, d("2027-01-15"))
        assertEquals(0, occurrencesIn(bi, YearMonth.of(2027, 2)).size)
        assertEquals(listOf(d("2027-03-15")), occurrencesIn(bi, YearMonth.of(2027, 3)))
        val yearly = Recurrence(Frequency.YEARLY, d("2026-03-10"), day = 10, month = 3)
        assertEquals(d("2027-03-10"), nextOccurrence(yearly, d("2026-12-14")))
    }

    @Test
    fun salaryCalendars() {
        val dec = d("2026-12-01") to d("2026-12-31")
        assertEquals(listOf(d("2026-12-15"), d("2026-12-31")), salaryOccurrences(Salary(amount = 1.0, recurrence = "Quincenal"), dec.first, dec.second))
        assertEquals(4, salaryOccurrences(Salary(amount = 1.0, recurrence = "Semanal"), dec.first, dec.second).size) // viernes 4, 11, 18, 25
        // Último hábil: mayo 2027 termina en lunes 31; enero 2027 en domingo 31 → viernes 29.
        assertEquals(listOf(d("2027-01-29")), salaryOccurrences(Salary(amount = 1.0, payDateType = "lastBusiness"), d("2027-01-01"), d("2027-01-31")))
        assertEquals(listOf(d("2027-02-28")), salaryOccurrences(Salary(amount = 1.0, payDateType = "specific", payDate = "31"), d("2027-02-01"), d("2027-02-28")))
    }
}
