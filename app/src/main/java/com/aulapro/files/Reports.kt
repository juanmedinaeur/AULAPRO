package com.aulapro.files

import com.aulapro.domain.AttendanceCalculator
import com.aulapro.domain.AttendanceEntry
import com.aulapro.domain.AttendanceStatus
import com.aulapro.domain.DateRange
import com.aulapro.domain.StudentData
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class StudentAttendance(val student: StudentData, val entries: List<AttendanceEntry>)

object Reports {
    private val date = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    private fun colored(status: AttendanceStatus, text: String) = ColoredCell(
        text,
        when (status) {
            AttendanceStatus.PRESENT -> CellColor.GREEN
            AttendanceStatus.LATE -> CellColor.YELLOW
            AttendanceStatus.ABSENT -> CellColor.RED
        },
    )

    fun studentList(students: List<StudentData>) = Sheet(
        "Estudiantes",
        listOf(listOf("Nombre completo", "Identificación", "Correo", "Teléfono")) +
            students.map { listOf(it.fullName, it.institutionalId.orEmpty(), it.email, it.phone) },
    )

    fun attendanceSummary(students: List<StudentAttendance>, range: DateRange) = Sheet(
        "Resumen",
        listOf(listOf("Nombre completo", "Identificación", "Sesiones", "Tardanzas", "Ausencias", "Fallas")) +
            students.map {
                val t = AttendanceCalculator.totals(it.entries, range)
                listOf(it.student.fullName, it.student.institutionalId.orEmpty(), t.sessions, t.late, t.absent, t.absences)
            },
    )

    /** Una columna por clase: P, T, A o vacío si no hay registro. */
    fun attendanceDetail(students: List<StudentAttendance>, range: DateRange): Sheet {
        val dates = students.flatMap { s -> s.entries.map { it.date } }.filter { it in range }.distinct().sorted()
        val header = listOf("Nombre completo", "Identificación") + dates.map { date.format(it) }
        val rows = students.map { s ->
            val byDate = s.entries.associateBy { it.date }
            listOf(s.student.fullName, s.student.institutionalId.orEmpty()) +
                dates.map { d -> byDate[d]?.status?.let { colored(it, it.short) } ?: "" }
        }
        return Sheet("Detalle", listOf(header) + rows)
    }

    /** Fallas por semana (lunes) o por mes. */
    fun byPeriod(name: String, students: List<StudentAttendance>, range: DateRange, periodStart: (LocalDate) -> LocalDate, label: (LocalDate) -> String): Sheet {
        val periods = students.flatMap { s -> s.entries.filter { it.date in range }.map { periodStart(it.date) } }.distinct().sorted()
        val rows = students.map { s ->
            val grouped = s.entries.filter { it.date in range }.groupBy { periodStart(it.date) }
            listOf<Any?>(s.student.fullName, s.student.institutionalId.orEmpty()) +
                periods.map { p -> grouped[p]?.sumOf { it.status.absences } }
        }
        return Sheet(name, listOf(listOf("Nombre completo", "Identificación") + periods.map(label)) + rows)
    }

    fun groupAttendance(students: List<StudentAttendance>, range: DateRange): List<Sheet> = listOf(
        attendanceSummary(students, range),
        attendanceDetail(students, range),
        byPeriod("Fallas por semana", students, range, { AttendanceCalculator.week(it).from!! }, { "Sem. " + date.format(it) }),
        byPeriod("Fallas por mes", students, range, { it.withDayOfMonth(1) }, { DateTimeFormatter.ofPattern("MM/yyyy").format(it) }),
    )

    fun studentHistory(student: StudentAttendance, range: DateRange) = Sheet(
        "Historial",
        listOf(listOf("Fecha", "Estado", "Fallas", "Nombre", "Identificación")) +
            student.entries.filter { it.date in range }.sortedBy { it.date }.map {
                listOf(date.format(it.date), colored(it.status, it.status.label), it.status.absences, student.student.fullName, student.student.institutionalId.orEmpty())
            },
    )
}
