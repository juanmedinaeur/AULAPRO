package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.toAgenda
import com.aulapro.domain.Agenda
import com.aulapro.domain.EventType
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(vm: MainViewModel, planner: PlannerViewModel, nav: NavHostController) {
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val students by vm.students.collectAsStateWithLifecycle()
    val registered by vm.groupsWithClassToday.collectAsStateWithLifecycle()
    val slots by planner.slots.collectAsStateWithLifecycle()
    val events by planner.events.collectAsStateWithLifecycle()
    val cuts by planner.cuts.collectAsStateWithLifecycle()
    val tasks by planner.tasks.collectAsStateWithLifecycle()

    val now = LocalDate.now()
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    val date = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", spanish).format(now)
    val agenda = toAgenda(events, cuts) { id -> subjects.firstOrNull { it.id == id }?.name.orEmpty() }
    val classes = slots.filter { it.dayOfWeek == now.dayOfWeek.value }
    val upcoming = Agenda.between(agenda, now, now.plusDays(30))
    val exams = upcoming.filter { it.type == EventType.EXAM || it.type == EventType.DELIVERY }.take(5)
    val closings = upcoming.filter { it.type == EventType.CUT_END }.take(3)
    val pending = tasks.filter { !it.done }

    Screen("AulaPro", vm) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column {
                    Text(greeting, style = MaterialTheme.typography.headlineMedium)
                    Text(date.replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("Asignaturas", subjects.size.toString(), Modifier.weight(1f))
                    StatCard("Grupos", groups.size.toString(), Modifier.weight(1f))
                    StatCard("Estudiantes", students.size.toString(), Modifier.weight(1f))
                }
            }
            item {
                Column {
                    Button(onClick = { nav.openTab("attendance") }, modifier = Modifier.fillMaxWidth()) { Text("Tomar asistencia") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { nav.navigate("students") }, modifier = Modifier.weight(1f)) { Text("Estudiantes") }
                        FilledTonalButton(onClick = { nav.openTab("calendar") }, modifier = Modifier.weight(1f)) { Text("Calendario") }
                    }
                }
            }

            item { SectionTitle("Clases de hoy") }
            if (classes.isEmpty()) {
                item { InfoCard("Sin clases programadas", "Toca para ver o editar tu horario", onClick = { nav.navigate("schedule") }) }
            }
            items(classes, key = { "c${it.id}" }) { slot ->
                val group = groups.firstOrNull { it.id == slot.groupId }
                val done = if (slot.groupId in registered) " · Asistencia registrada" else ""
                InfoCard(group?.subjectName ?: "Clase", slotText(slot, group) + done, onClick = { nav.navigate("take/${slot.groupId}") })
            }

            if (exams.isNotEmpty()) {
                item { SectionTitle("Próximos exámenes y entregas") }
                items(exams) { InfoCard(it.title, agendaSubtitle(it), onClick = { nav.openTab("calendar") }) }
            }

            item { SectionTitle("Pendientes (${pending.size})") }
            items(pending.take(5), key = { "t${it.id}" }) { task ->
                TaskCard(planner, task, taskSubtitle(task, subjects, groups), onClick = { nav.navigate("tasks") })
            }
            item { OutlinedButton(onClick = { nav.navigate("tasks") }, modifier = Modifier.fillMaxWidth()) { Text("Ver pendientes") } }

            if (closings.isNotEmpty()) {
                item { SectionTitle("Próximos cierres de corte") }
                items(closings) { item ->
                    InfoCard(item.title, agendaSubtitle(item), onClick = { item.cutId?.let { nav.navigate("cut/$it") } })
                }
            }

            item { SectionTitle("Mis asignaturas") }
            if (subjects.isEmpty()) {
                item {
                    EmptyState("Aún no hay asignaturas.")
                    Button(onClick = { nav.openTab("subjects") }, modifier = Modifier.fillMaxWidth()) { Text("Crear la primera") }
                }
            }
            items(subjects, key = { "a${it.id}" }) { s ->
                InfoCard(s.name, "${s.period} · ${s.groupCount} grupo(s) · ${s.studentCount} estudiante(s)", onClick = { nav.navigate("subject/${s.id}") })
            }
        }
    }
}
