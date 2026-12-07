package com.aulapro

import com.aulapro.domain.AttendanceCalculator
import com.aulapro.domain.AttendanceEntry
import com.aulapro.domain.AttendanceStatus.ABSENT
import com.aulapro.domain.AttendanceStatus.LATE
import com.aulapro.domain.AttendanceStatus.PRESENT
import com.aulapro.domain.AttendanceTotals
import com.aulapro.domain.DateRange
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AttendanceTest {
    private fun d(m: Int, day: Int) = LocalDate.of(2026, m, day)

    @Test fun reglasDeFallas() {
        assertEquals(listOf(0, 1, 2), listOf(PRESENT, LATE, ABSENT).map { it.absences })
    }

    @Test fun totalesSemanaMesYSemestre() {
        val entries = listOf(
            AttendanceEntry(d(10, 5), ABSENT),
            AttendanceEntry(d(11, 2), LATE),
            AttendanceEntry(d(11, 30), ABSENT), // lunes
            AttendanceEntry(d(12, 1), LATE),
            AttendanceEntry(d(12, 3), PRESENT),
        )
        val s = AttendanceCalculator.summary(entries, d(12, 3))
        assertEquals(AttendanceTotals(3, 1, 1, 3), s.week) // cruza noviembre y diciembre
        assertEquals(AttendanceTotals(2, 1, 0, 1), s.month)
        assertEquals(AttendanceTotals(5, 2, 2, 6), s.semester)
    }

    @Test fun semanaDeLunesADomingo() {
        assertEquals(DateRange(d(11, 30), d(12, 6)), AttendanceCalculator.week(d(12, 6)))
    }

    @Test fun filtroIncluyeLosExtremos() {
        val entries = (1..5).map { AttendanceEntry(d(12, it), ABSENT) }
        assertEquals(6, AttendanceCalculator.totals(entries, DateRange(d(12, 2), d(12, 4))).absences)
    }

    @Test fun sinRegistrosNoHayFallas() {
        assertEquals(AttendanceTotals(0, 0, 0, 0), AttendanceCalculator.totals(emptyList()))
    }
}
