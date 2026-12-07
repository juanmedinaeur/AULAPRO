package com.aulapro.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Reglas para clases de dos horas. */
enum class AttendanceStatus(val label: String, val short: String, val absences: Int) {
    PRESENT("Presente", "P", 0),
    LATE("Tarde", "T", 1),
    ABSENT("Ausente", "A", 2),
}

data class AttendanceEntry(val date: LocalDate, val status: AttendanceStatus)

data class AttendanceTotals(val sessions: Int, val late: Int, val absent: Int, val absences: Int)

data class DateRange(val from: LocalDate? = null, val to: LocalDate? = null) {
    operator fun contains(date: LocalDate): Boolean =
        (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to))
}

data class PeriodSummary(val week: AttendanceTotals, val month: AttendanceTotals, val semester: AttendanceTotals)

object AttendanceCalculator {
    fun totals(entries: List<AttendanceEntry>, range: DateRange = DateRange()): AttendanceTotals {
        val inRange = entries.filter { it.date in range }
        return AttendanceTotals(
            sessions = inRange.size,
            late = inRange.count { it.status == AttendanceStatus.LATE },
            absent = inRange.count { it.status == AttendanceStatus.ABSENT },
            absences = inRange.sumOf { it.status.absences },
        )
    }

    /** Semana de lunes a domingo. */
    fun week(day: LocalDate): DateRange {
        val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return DateRange(monday, monday.plusDays(6))
    }

    fun month(day: LocalDate): DateRange =
        DateRange(day.withDayOfMonth(1), day.withDayOfMonth(day.lengthOfMonth()))

    /** El semestre es todo el historial de la matrícula (la asignatura pertenece a un periodo). */
    fun summary(entries: List<AttendanceEntry>, today: LocalDate) =
        PeriodSummary(totals(entries, week(today)), totals(entries, month(today)), totals(entries))
}
