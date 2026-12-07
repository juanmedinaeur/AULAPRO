package com.aulapro.data

import com.aulapro.domain.Agenda
import com.aulapro.domain.AgendaItem
import com.aulapro.domain.CutDates
import com.aulapro.domain.DueTask
import com.aulapro.domain.EventType
import java.time.LocalDate

fun CutEntity.toDates() = CutDates(id, subjectId, name, startDay?.let { LocalDate.ofEpochDay(it) }, endDay?.let { LocalDate.ofEpochDay(it) })

fun EventEntity.toItem() = AgendaItem(
    LocalDate.ofEpochDay(epochDay), minute, title, EventType.valueOf(type), subjectId, remind, eventId = id, cutId = cutId,
)

fun TaskEntity.toDueTask() = DueTask(title, dueDay?.let { LocalDate.ofEpochDay(it) }, done)

/** Eventos propios más los inicios y cierres de cada corte. */
fun toAgenda(events: List<EventEntity>, cuts: List<CutEntity>, subjectName: (Long) -> String): List<AgendaItem> =
    Agenda.sorted(events.map { it.toItem() } + Agenda.fromCuts(cuts.map { it.toDates() }, subjectName))
