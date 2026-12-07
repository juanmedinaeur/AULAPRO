package com.aulapro

import com.aulapro.domain.AttendanceEntry
import com.aulapro.domain.AttendanceStatus
import com.aulapro.domain.DateRange
import com.aulapro.domain.StudentData
import com.aulapro.files.CellColor
import com.aulapro.files.ColoredCell
import com.aulapro.files.Csv
import com.aulapro.files.Reports
import com.aulapro.files.Sheet
import com.aulapro.files.StudentAttendance
import com.aulapro.files.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExportTest {
    private val student = StudentAttendance(
        StudentData("Ana <&> \"Pérez\"", "007", "a@b.co", "+57 300"),
        listOf(
            AttendanceEntry(LocalDate.of(2026, 11, 30), AttendanceStatus.ABSENT),
            AttendanceEntry(LocalDate.of(2026, 12, 1), AttendanceStatus.LATE),
        ),
    )

    @Test fun xlsxIdaYVuelta() {
        val bytes = Xlsx.write(listOf(Reports.studentList(listOf(student.student)), Sheet("Números", listOf(listOf("n"), listOf(4.5)))))
        val sheets = Xlsx.read(bytes.inputStream())
        assertEquals(listOf("Estudiantes", "Números"), sheets.map { it.name })
        assertEquals(listOf("Ana <&> \"Pérez\"", "007", "a@b.co", "+57 300"), sheets[0].rows[1])
        assertEquals("4.5", sheets[1].rows[1][0])
    }

    @Test fun informeDeGrupo() {
        val sheets = Reports.groupAttendance(listOf(student), DateRange())
        assertEquals(listOf<Any?>("Ana <&> \"Pérez\"", "007", 2, 1, 1, 3), sheets[0].rows[1])
        assertEquals(listOf("30/11/2026", "01/12/2026"), sheets[1].rows[0].drop(2))
        assertEquals(listOf<Any?>(3), sheets[2].rows[1].drop(2)) // una sola semana
        assertEquals(listOf<Any?>(2, 1), sheets[3].rows[1].drop(2)) // dos meses
    }

    @Test fun estadosConColor() {
        val range = DateRange()
        val detail = Reports.attendanceDetail(listOf(student), range)
        assertEquals(listOf(ColoredCell("A", CellColor.RED), ColoredCell("T", CellColor.YELLOW)), detail.rows[1].drop(2))
        val history = Reports.studentHistory(student, range)
        assertEquals(ColoredCell("Ausente", CellColor.RED), history.rows[1][1])
        // El texto se conserva al releer el Excel y al exportar CSV.
        assertEquals(listOf("A", "T"), Xlsx.read(Xlsx.write(listOf(detail)).inputStream())[0].rows[1].drop(2))
        assertTrue(Csv.decode(Csv.write(detail.rows)).contains(";A;T"))
    }

    @Test fun nombresDeHojaRepetidosOLargos() {
        val long = "x".repeat(40)
        val names = Xlsx.read(Xlsx.write(listOf(Sheet(long, emptyList()), Sheet(long, emptyList()))).inputStream()).map { it.name }
        assertTrue(names.all { it.length <= 31 })
        assertEquals(2, names.toSet().size)
    }

    @Test fun csvNeutralizaFormulasPeroNoTelefonos() {
        val text = Csv.decode(Csv.write(listOf(listOf("=1+1", "+57 300", -2))))
        assertEquals("'=1+1;+57 300;-2\r\n", text)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rechazaArchivoQueNoEsXlsx() {
        Xlsx.read("hola".toByteArray().inputStream())
    }
}
