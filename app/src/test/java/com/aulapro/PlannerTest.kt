package com.aulapro

import com.aulapro.domain.Agenda
import com.aulapro.domain.AgendaItem
import com.aulapro.domain.CutDates
import com.aulapro.domain.CutRules
import com.aulapro.domain.DueTask
import com.aulapro.domain.EventType
import com.aulapro.domain.Schedule
import com.aulapro.domain.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PlannerTest {
    private val today = LocalDate.of(2026, 12, 7)

    @Test fun horariosValidosYCruces() {
        val a = TimeSlot(1, 7 * 60, 9 * 60)
        assertNull(Schedule.error(a))
        assertNotNull(Schedule.error(TimeSlot(1, 600, 600)))
        assertTrue(Schedule.overlaps(a, TimeSlot(1, 8 * 60, 10 * 60)))
        assertFalse(Schedule.overlaps(a, TimeSlot(1, 9 * 60, 11 * 60)))
        assertFalse(Schedule.overlaps(a, TimeSlot(2, 7 * 60, 9 * 60)))
        assertEquals("07:05", Schedule.time(425))
    }

    @Test fun porcentajesConDistintasConfiguraciones() {
        assertTrue(CutRules.status(listOf(50.0, 50.0)).complete)
        assertTrue(CutRules.status(listOf(30.0, 30.0, 40.0)).complete)
        assertTrue(CutRules.status(listOf(33.33, 33.33, 33.34)).complete)
        assertTrue(CutRules.status(listOf(20.0, 20.0, 20.0, 40.0)).complete)
        assertFalse(CutRules.status(listOf(30.0, 30.0)).complete)
        assertEquals("Los cortes suman 60 %: falta 40 %", CutRules.status(listOf(30.0, 30.0)).message)
        assertTrue(CutRules.status(listOf(60.0, 50.0)).exceeded)
    }

    @Test fun validacionDeCorte() {
        assertEquals(33.5, CutRules.parseWeight("33,5 %")!!, 0.0001)
        assertEquals(0.0, CutRules.parseWeight("")!!, 0.0)
        assertNull(CutRules.parseWeight("120"))
        assertNull(CutRules.parseWeight("abc"))
        assertNull(CutRules.error("Corte 1", 40.0, listOf(60.0), today, today))
        assertNotNull(CutRules.error("Corte 1", 41.0, listOf(60.0), null, null))
        assertNotNull(CutRules.error("Corte 1", 10.0, emptyList(), today, today.minusDays(1)))
        assertNotNull(CutRules.error(" ", 10.0, emptyList(), null, null))
    }

    @Test fun cortesAparecenEnLaAgenda() {
        val items = Agenda.fromCuts(listOf(CutDates(1, 2, "Corte 1", today, null))) { "Francés II" }
        assertEquals(listOf("Inicia Corte 1 · Francés II"), items.map { it.title })
        assertEquals(EventType.CUT_START, items.single().type)
    }

    @Test fun cuadriculaDelMes() {
        val grid = Agenda.monthGrid(YearMonth.of(2026, 12)) // 1 de diciembre de 2026 es martes
        assertNull(grid[0][0])
        assertEquals(LocalDate.of(2026, 12, 1), grid[0][1])
        assertTrue(grid.all { it.size == 7 })
        assertEquals(31, grid.flatten().filterNotNull().size)
    }

    @Test fun avisoSoloConLoCercano() {
        fun event(days: Long, title: String, remind: Boolean = true) =
            AgendaItem(today.plusDays(days), null, title, EventType.EXAM, null, remind)
        val lines = Agenda.reminderLines(
            listOf(event(1, "Parcial"), event(5, "Lejano"), event(0, "Silenciado", false), event(-1, "Pasado")),
            listOf(
                DueTask("Subir notas", today.minusDays(2), false),
                DueTask("Hecha", today, true),
                DueTask("Sin fecha", null, false),
            ),
            today, 1,
        )
        assertEquals(listOf("Mañana: Parcial", "Vencido: Subir notas"), lines)
    }
}
