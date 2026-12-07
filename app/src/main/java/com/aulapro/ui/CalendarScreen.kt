package com.aulapro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.EventEntity
import com.aulapro.data.GroupInfo
import com.aulapro.data.SubjectSummary
import com.aulapro.data.toAgenda
import com.aulapro.domain.Agenda
import com.aulapro.domain.AgendaItem
import com.aulapro.domain.AttendanceCalculator
import com.aulapro.domain.EventType
import com.aulapro.domain.Schedule
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

fun agendaSubtitle(item: AgendaItem): String = listOfNotNull(
    item.type.label,
    item.date.pretty(),
    item.minute?.let { Schedule.time(it) },
).joinToString(" · ")

@Composable
fun EventDialog(
    planner: PlannerViewModel,
    subjects: List<SubjectSummary>,
    groups: List<GroupInfo>,
    initial: EventEntity,
    onDismiss: () -> Unit,
) {
    var event by remember { mutableStateOf(initial) }
    var deleting by remember { mutableStateOf(false) }
    EditorDialog(
        if (initial.id == 0L) "Nuevo evento" else "Editar evento",
        if (event.title.isBlank()) "Escribe el título" else null,
        onSave = { val result = event; planner.launchSafe("Evento guardado") { planner.repo.saveEvent(result) } },
        onDismiss = onDismiss,
    ) {
        TextInput("Título", event.title) { event = event.copy(title = it) }
        Picker(
            "Tipo", EventType.valueOf(event.type), EventType.entries.filter { it.manual }, { it.label }, Modifier.fillMaxWidth(),
        ) { event = event.copy(type = it.name) }
        DateButton("Fecha", LocalDate.ofEpochDay(event.epochDay), Modifier.fillMaxWidth()) { event = event.copy(epochDay = it.toEpochDay()) }
        TimeButton("Hora (opcional)", event.minute, Modifier.fillMaxWidth()) { event = event.copy(minute = it) }
        if (event.minute != null) TextButton(onClick = { event = event.copy(minute = null) }) { Text("Quitar hora") }
        SubjectPicker(subjects, event.subjectId) { event = event.copy(subjectId = it, groupId = null, cutId = null) }
        GroupPicker(groups, event.subjectId, event.groupId) { event = event.copy(groupId = it) }
        TextInput("Notas", event.notes, 2) { event = event.copy(notes = it) }
        CheckRow("Incluir en los avisos", event.remind) { event = event.copy(remind = it) }
        if (initial.id != 0L) {
            TextButton(onClick = { deleting = true }) { Text("Eliminar evento", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (deleting) {
        ConfirmDialog(
            "¿Eliminar evento?", initial.title, "Eliminar",
            onConfirm = { planner.launchSafe { planner.repo.deleteEvent(initial.id) }; onDismiss() },
            onDismiss = { deleting = false },
        )
    }
}

private enum class CalendarMode(val label: String) { MONTH("Mes"), WEEK("Semana"), DAY("Día") }

@Composable
fun CalendarScreen(main: MainViewModel, planner: PlannerViewModel, nav: NavHostController) {
    val subjects by main.subjects.collectAsStateWithLifecycle()
    val groups by main.groups.collectAsStateWithLifecycle()
    val events by planner.events.collectAsStateWithLifecycle()
    val cuts by planner.cuts.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(CalendarMode.MONTH) }
    var selectedDay by remember { mutableStateOf(LocalDate.now().toEpochDay()) }
    var editing by remember { mutableStateOf<EventEntity?>(null) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    val agenda = toAgenda(events, cuts) { id -> subjects.firstOrNull { it.id == id }?.name.orEmpty() }

    fun move(step: Long) {
        selectedDay = when (mode) {
            CalendarMode.MONTH -> selected.plusMonths(step)
            CalendarMode.WEEK -> selected.plusWeeks(step)
            CalendarMode.DAY -> selected.plusDays(step)
        }.toEpochDay()
    }

    val week = AttendanceCalculator.week(selected)
    val visible = if (mode == CalendarMode.WEEK) {
        Agenda.between(agenda, week.from!!, week.to!!)
    } else {
        Agenda.between(agenda, selected, selected)
    }
    val title = when (mode) {
        CalendarMode.MONTH -> DateTimeFormatter.ofPattern("MMMM yyyy", spanish).format(selected)
        CalendarMode.WEEK -> "${week.from!!.pretty()} – ${week.to!!.pretty()}"
        CalendarMode.DAY -> selected.pretty()
    }

    fun open(item: AgendaItem) {
        val event = events.firstOrNull { it.id == item.eventId }
        if (event != null) editing = event else item.cutId?.let { nav.navigate("cut/$it") }
    }

    Screen(
        "Calendario", planner,
        actions = { TextButton(onClick = { selectedDay = LocalDate.now().toEpochDay() }) { Text("Hoy") } },
        fab = {
            FloatingActionButton(onClick = { editing = EventEntity(title = "", type = EventType.EXAM.name, epochDay = selectedDay) }) {
                Icon(Icons.Default.Add, "Nuevo evento")
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { move(-1) }) { Text("‹ Antes") }
                    Text(title.replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    TextButton(onClick = { move(1) }) { Text("Después ›") }
                }
            }
            if (mode == CalendarMode.MONTH) {
                item { MonthGrid(selected, agenda) { selectedDay = it.toEpochDay() } }
                item { SectionTitle(selected.pretty().replaceFirstChar { it.uppercase() }) }
            }
            if (visible.isEmpty()) item { EmptyState("No hay eventos.") }
            items(visible) { item ->
                InfoCard(item.title, agendaSubtitle(item), onClick = { open(item) })
            }
        }
    }
    editing?.let { EventDialog(planner, subjects, groups, it) { editing = null } }
}

@Composable
private fun MonthGrid(selected: LocalDate, items: List<AgendaItem>, onSelect: (LocalDate) -> Unit) {
    val withEvents = items.map { it.date }.toSet()
    val today = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach {
                Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
            }
        }
        Agenda.monthGrid(YearMonth.from(selected)).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    val isSelected = date == selected
                    val background = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        date == today -> MaterialTheme.colorScheme.primaryContainer
                        else -> Color.Transparent
                    }
                    val foreground = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .padding(1.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(background)
                            .clickable(enabled = date != null) { date?.let(onSelect) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (date != null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${date.dayOfMonth}", color = foreground)
                                Text(if (date in withEvents) "•" else " ", color = foreground)
                            }
                        }
                    }
                }
            }
        }
    }
}
