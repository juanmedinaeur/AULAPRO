package com.aulapro.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

enum class EventType(val label: String) {
    EXAM("Examen"),
    DELIVERY("Entrega"),
    ACTIVITY("Actividad"),
    IMPORTANT("Fecha importante"),
    MEETING("Reunión"),
    INSTITUTIONAL("Institucional"),
    PERSONAL("Personal"),
    REMINDER("Recordatorio"),
    CUT_START("Inicio de corte"),
    CUT_END("Cierre de corte");

    /** Los inicios y cierres salen de los cortes; no se crean a mano. */
    val manual: Boolean get() = this != CUT_START && this != CUT_END
}

enum class Priority(val label: String) { LOW("Baja"), MEDIUM("Media"), HIGH("Alta") }

enum class DocCategory(val label: String) { ACT("Acta de concertación"), MATERIAL("Material"), EXAM("Examen"), OTHER("Otro") }

data class TimeSlot(val dayOfWeek: Int, val startMinute: Int, val endMinute: Int)

object Schedule {
    private val days = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

    fun dayName(dayOfWeek: Int): String = days[dayOfWeek - 1]

    fun time(minute: Int): String = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)

    fun error(slot: TimeSlot): String? = when {
        slot.dayOfWeek !in 1..7 -> "Elige un día"
        slot.startMinute !in 0 until 24 * 60 || slot.endMinute !in 0 until 24 * 60 -> "La hora no es válida"
        slot.endMinute <= slot.startMinute -> "La hora final debe ser posterior a la inicial"
        else -> null
    }

    /** Terminar justo cuando empieza otra clase no es un cruce. */
    fun overlaps(a: TimeSlot, b: TimeSlot): Boolean =
        a.dayOfWeek == b.dayOfWeek && a.startMinute < b.endMinute && b.startMinute < a.endMinute
}

data class WeightStatus(val total: Double) {
    val complete: Boolean get() = kotlin.math.abs(total - 100.0) < 0.01
    val exceeded: Boolean get() = total > 100.01
    val message: String
        get() = when {
            complete -> "Los cortes suman 100 %"
            exceeded -> "Los cortes suman ${CutRules.percent(total)}: se pasan del 100 %"
            else -> "Los cortes suman ${CutRules.percent(total)}: falta ${CutRules.percent(100 - total)}"
        }
}

object CutRules {
    fun percent(value: Double): String =
        value.toBigDecimal().setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " %"

    /** Acepta coma o punto decimal; vacío significa "aún sin definir" (0). */
    fun parseWeight(text: String): Double? {
        val clean = text.trim().removeSuffix("%").trim().replace(',', '.')
        if (clean.isEmpty()) return 0.0
        return clean.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
    }

    fun status(weights: List<Double>) = WeightStatus(weights.sum())

    fun error(name: String, weight: Double?, otherWeights: List<Double>, start: LocalDate?, end: LocalDate?): String? = when {
        name.isBlank() -> "Escribe el nombre del corte"
        weight == null -> "El porcentaje debe estar entre 0 y 100"
        status(otherWeights + weight).exceeded -> "Con ${percent(weight)} los cortes se pasan del 100 %"
        start != null && end != null && end.isBefore(start) -> "La fecha final es anterior a la inicial"
        else -> null
    }
}

data class AgendaItem(
    val date: LocalDate,
    val minute: Int?,
    val title: String,
    val type: EventType,
    val subjectId: Long?,
    val remind: Boolean,
    /** null en los inicios y cierres de corte. */
    val eventId: Long? = null,
    val cutId: Long? = null,
)

data class CutDates(val id: Long, val subjectId: Long, val name: String, val start: LocalDate?, val end: LocalDate?)

data class DueTask(val title: String, val due: LocalDate?, val done: Boolean)

object Agenda {
    fun fromCuts(cuts: List<CutDates>, subjectName: (Long) -> String): List<AgendaItem> = cuts.flatMap { cut ->
        fun item(date: LocalDate, type: EventType, verb: String) =
            AgendaItem(date, null, "$verb ${cut.name} · ${subjectName(cut.subjectId)}", type, cut.subjectId, true, cutId = cut.id)
        listOfNotNull(
            cut.start?.let { item(it, EventType.CUT_START, "Inicia") },
            cut.end?.let { item(it, EventType.CUT_END, "Cierra") },
        )
    }

    /** Por fecha; sin hora primero. */
    fun sorted(items: List<AgendaItem>): List<AgendaItem> =
        items.sortedWith(compareBy<AgendaItem>({ it.date }, { it.minute ?: -1 }, { it.title.lowercase() }))

    fun between(items: List<AgendaItem>, from: LocalDate, to: LocalDate): List<AgendaItem> =
        sorted(items.filter { !it.date.isBefore(from) && !it.date.isAfter(to) })

    /** Semanas de lunes a domingo; null en los huecos antes y después del mes. */
    fun monthGrid(month: YearMonth): List<List<LocalDate?>> {
        val lead = month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
        val cells = List<LocalDate?>(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        return cells.chunked(7).map { week -> week + List<LocalDate?>(7 - week.size) { null } }
    }

    /** Líneas del aviso diario; vacío = no molestar. */
    fun reminderLines(items: List<AgendaItem>, tasks: List<DueTask>, today: LocalDate, daysAhead: Int): List<String> {
        val limit = today.plusDays(daysAhead.toLong())
        fun whenText(date: LocalDate) = when {
            date.isBefore(today) -> "Vencido"
            date == today -> "Hoy"
            date == today.plusDays(1) -> "Mañana"
            else -> String.format(Locale.ROOT, "%02d/%02d", date.dayOfMonth, date.monthValue)
        }
        val events = between(items.filter { it.remind }, today, limit).map { "${whenText(it.date)}: ${it.title}" }
        val pending = tasks
            .filter { !it.done && it.due != null && !it.due.isAfter(limit) }
            .sortedBy { it.due }
            .map { "${whenText(it.due!!)}: ${it.title}" }
        return events + pending
    }
}
