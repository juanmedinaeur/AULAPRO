package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.GroupInfo
import com.aulapro.data.SlotEntity
import com.aulapro.domain.Schedule
import com.aulapro.domain.TimeSlot
import java.time.LocalDate

fun SlotEntity.toTime() = TimeSlot(dayOfWeek, startMinute, endMinute)

fun slotText(slot: SlotEntity, group: GroupInfo?): String = listOfNotNull(
    "${Schedule.time(slot.startMinute)}–${Schedule.time(slot.endMinute)}",
    group?.let { "Grupo ${it.name}" },
    slot.room.takeIf { it.isNotBlank() }?.let { "Salón $it" },
).joinToString(" · ")

@Composable
private fun SlotDialog(
    planner: PlannerViewModel,
    groups: List<GroupInfo>,
    slots: List<SlotEntity>,
    initial: SlotEntity,
    onDismiss: () -> Unit,
) {
    var slot by remember { mutableStateOf(initial) }
    val clash = slots.firstOrNull { it.id != slot.id && Schedule.overlaps(it.toTime(), slot.toTime()) }
    val error = if (groups.none { it.id == slot.groupId }) "Elige un grupo" else Schedule.error(slot.toTime())
    EditorDialog(
        if (initial.id == 0L) "Nueva clase" else "Editar clase", error,
        onSave = { val result = slot; planner.launchSafe("Horario guardado") { planner.repo.saveSlot(result) } },
        onDismiss = onDismiss,
    ) {
        Picker(
            "Grupo", slot.groupId, groups.map { it.id },
            { id -> groups.firstOrNull { it.id == id }?.let { "${it.subjectName} · ${it.name}" } ?: "Elegir" },
            Modifier.fillMaxWidth(),
        ) { slot = slot.copy(groupId = it) }
        Picker("Día", slot.dayOfWeek, (1..7).toList(), { Schedule.dayName(it) }, Modifier.fillMaxWidth()) { slot = slot.copy(dayOfWeek = it) }
        TimeButton("Inicio", slot.startMinute, Modifier.fillMaxWidth()) {
            // Las clases habituales duran dos horas.
            slot = slot.copy(startMinute = it, endMinute = minOf(it + 120, 24 * 60 - 1))
        }
        TimeButton("Fin", slot.endMinute, Modifier.fillMaxWidth()) { slot = slot.copy(endMinute = it) }
        TextInput("Salón (opcional)", slot.room) { slot = slot.copy(room = it) }
        if (clash != null) {
            Text(
                "Aviso: se cruza con otra clase de ${Schedule.time(clash.startMinute)} a ${Schedule.time(clash.endMinute)}.",
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun ScheduleScreen(main: MainViewModel, planner: PlannerViewModel, nav: NavHostController, back: () -> Unit) {
    val groups by main.groups.collectAsStateWithLifecycle()
    val slots by planner.slots.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<SlotEntity?>(null) }
    var deleting by remember { mutableStateOf<SlotEntity?>(null) }
    val today = LocalDate.now().dayOfWeek.value

    Screen(
        "Horario semanal", planner, onBack = back,
        fab = {
            if (groups.isNotEmpty()) {
                FloatingActionButton(onClick = { editing = SlotEntity(groupId = groups.first().id, dayOfWeek = today, startMinute = 8 * 60, endMinute = 10 * 60) }) {
                    Icon(Icons.Default.Add, "Nueva clase")
                }
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (groups.isEmpty()) item { EmptyState("Primero crea una asignatura y un grupo.") }
            else if (slots.isEmpty()) item { EmptyState("Toca + para añadir tus clases habituales.") }
            for (day in 1..7) {
                val ofDay = slots.filter { it.dayOfWeek == day }
                if (ofDay.isEmpty()) continue
                item(key = "d$day") { SectionTitle(Schedule.dayName(day) + if (day == today) " (hoy)" else "") }
                for (slot in ofDay) {
                    item(key = "s${slot.id}") {
                        val group = groups.firstOrNull { it.id == slot.groupId }
                        InfoCard(group?.subjectName ?: "Clase", slotText(slot, group), onClick = { nav.navigate("take/${slot.groupId}") }) {
                            IconButton(onClick = { editing = slot }) { Icon(Icons.Default.Edit, "Editar") }
                            IconButton(onClick = { deleting = slot }) { Icon(Icons.Default.Delete, "Eliminar") }
                        }
                    }
                }
            }
        }
    }
    editing?.let { SlotDialog(planner, groups, slots, it) { editing = null } }
    deleting?.let { slot ->
        ConfirmDialog(
            "¿Quitar del horario?", "La asistencia ya registrada no se borra.", "Quitar",
            onConfirm = { planner.launchSafe { planner.repo.deleteSlot(slot.id) } },
            onDismiss = { deleting = null },
        )
    }
}
