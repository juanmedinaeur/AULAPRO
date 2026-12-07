package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aulapro.data.GroupInfo
import com.aulapro.data.SubjectSummary
import com.aulapro.data.TaskEntity
import com.aulapro.domain.Priority
import java.time.LocalDate

fun taskSubtitle(task: TaskEntity, subjects: List<SubjectSummary>, groups: List<GroupInfo>): String {
    val due = task.dueDay?.let { LocalDate.ofEpochDay(it) }
    return listOfNotNull(
        subjects.firstOrNull { it.id == task.subjectId }?.name,
        groups.firstOrNull { it.id == task.groupId }?.let { "Grupo ${it.name}" },
        due?.let { (if (!task.done && it.isBefore(LocalDate.now())) "Vencida " else "Para ") + it.pretty() },
        "Prioridad ${Priority.entries[task.priority].label.lowercase()}",
    ).joinToString(" · ")
}

@Composable
fun TaskCard(planner: PlannerViewModel, task: TaskEntity, subtitle: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    InfoCard(task.title, subtitle, onClick = onClick) {
        Checkbox(task.done, { done -> planner.launchSafe { planner.repo.saveTask(task.copy(done = done)) } })
        trailing()
    }
}

@Composable
private fun TaskDialog(
    planner: PlannerViewModel,
    subjects: List<SubjectSummary>,
    groups: List<GroupInfo>,
    initial: TaskEntity,
    onDismiss: () -> Unit,
) {
    var task by remember { mutableStateOf(initial) }
    EditorDialog(
        if (initial.id == 0L) "Nueva tarea" else "Editar tarea",
        if (task.title.isBlank()) "Escribe el título" else null,
        onSave = { val result = task; planner.launchSafe("Tarea guardada") { planner.repo.saveTask(result) } },
        onDismiss = onDismiss,
    ) {
        TextInput("Título", task.title) { task = task.copy(title = it) }
        TextInput("Descripción", task.description, 2) { task = task.copy(description = it) }
        SubjectPicker(subjects, task.subjectId) { task = task.copy(subjectId = it, groupId = null) }
        GroupPicker(groups, task.subjectId, task.groupId) { task = task.copy(groupId = it) }
        DateButton("Fecha límite", task.dueDay?.let { LocalDate.ofEpochDay(it) }, Modifier.fillMaxWidth()) { task = task.copy(dueDay = it.toEpochDay()) }
        if (task.dueDay != null) TextButton(onClick = { task = task.copy(dueDay = null) }) { Text("Quitar fecha") }
        Picker("Prioridad", task.priority, listOf(0, 1, 2), { Priority.entries[it].label }, Modifier.fillMaxWidth()) { task = task.copy(priority = it) }
    }
}

@Composable
fun TasksScreen(main: MainViewModel, planner: PlannerViewModel, back: () -> Unit) {
    val subjects by main.subjects.collectAsStateWithLifecycle()
    val groups by main.groups.collectAsStateWithLifecycle()
    val tasks by planner.tasks.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<Long?>(null) }
    var showDone by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    var deleting by remember { mutableStateOf<TaskEntity?>(null) }
    val visible = tasks.filter { it.done == showDone && (filter == null || it.subjectId == filter) }

    Screen(
        "Pendientes", planner, onBack = back,
        fab = {
            FloatingActionButton(onClick = { editing = TaskEntity(title = "", subjectId = filter) }) { Icon(Icons.Default.Add, "Nueva tarea") }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SubjectPicker(subjects, filter, emptyLabel = "Todas") { filter = it } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !showDone, onClick = { showDone = false }, label = { Text("Pendientes") })
                    FilterChip(selected = showDone, onClick = { showDone = true }, label = { Text("Completadas") })
                }
            }
            if (visible.isEmpty()) item { EmptyState(if (showDone) "No hay tareas completadas." else "No hay pendientes.") }
            items(visible, key = { it.id }) { task ->
                TaskCard(planner, task, taskSubtitle(task, subjects, groups), onClick = { editing = task }) {
                    IconButton(onClick = { deleting = task }) { Icon(Icons.Default.Delete, "Eliminar") }
                }
            }
        }
    }
    editing?.let { TaskDialog(planner, subjects, groups, it) { editing = null } }
    deleting?.let { task ->
        ConfirmDialog(
            "¿Eliminar tarea?", task.title, "Eliminar",
            onConfirm = { planner.launchSafe { planner.repo.deleteTask(task.id) } },
            onDismiss = { deleting = null },
        )
    }
}
