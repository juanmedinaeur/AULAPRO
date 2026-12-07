package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.GroupEntity
import com.aulapro.data.GroupInfo
import com.aulapro.data.SubjectEntity
import com.aulapro.data.SubjectSummary

@Composable
private fun SubjectDialog(vm: MainViewModel, subject: SubjectSummary?, onDismiss: () -> Unit) {
    FormDialog(
        if (subject == null) "Nueva asignatura" else "Editar asignatura",
        listOf(
            Field("Nombre", subject?.name.orEmpty()),
            Field("Código (opcional)", subject?.code.orEmpty()),
            Field("Periodo académico (ej. 2027-1)", subject?.period.orEmpty()),
            Field("Descripción", subject?.description.orEmpty()),
            Field("Número de cortes", (subject?.cutCount ?: 3).toString(), KeyboardType.Number),
        ),
        onSave = { v ->
            vm.launchSafe("Asignatura guardada") {
                vm.repo.saveSubject(
                    SubjectEntity(
                        id = subject?.id ?: 0,
                        name = v[0].trim(), code = v[1].trim(), period = v[2].trim(), description = v[3].trim(),
                        cutCount = requireNotNull(v[4].trim().toIntOrNull()) { "El número de cortes no es válido" },
                    ),
                )
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun SubjectsScreen(vm: MainViewModel, nav: NavHostController) {
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    Screen(
        "Asignaturas", vm,
        fab = { FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "Nueva asignatura") } },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (subjects.isEmpty()) item { EmptyState("Toca + para crear una asignatura.") }
            items(subjects, key = { it.id }) { s ->
                InfoCard(
                    s.name,
                    listOf(s.code, s.period, "${s.groupCount} grupo(s)").filter { it.isNotBlank() }.joinToString(" · "),
                    onClick = { nav.navigate("subject/${s.id}") },
                )
            }
        }
    }
    if (creating) SubjectDialog(vm, null) { creating = false }
}

@Composable
fun SubjectScreen(vm: MainViewModel, nav: NavHostController, subjectId: Long, back: () -> Unit) {
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val allGroups by vm.groups.collectAsStateWithLifecycle()
    val subject = subjects.firstOrNull { it.id == subjectId }
    val groups = allGroups.filter { it.subjectId == subjectId }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var groupForm by remember { mutableStateOf<GroupEntity?>(null) }
    var groupToDelete by remember { mutableStateOf<GroupInfo?>(null) }

    Screen(
        subject?.name ?: "Asignatura", vm, onBack = back,
        actions = {
            IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "Editar asignatura") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Default.Delete, "Eliminar asignatura") }
        },
        fab = {
            ExtendedFloatingActionButton(onClick = { groupForm = GroupEntity(subjectId = subjectId, name = "") }) { Text("Nuevo grupo") }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (subject != null) {
                item {
                    Column {
                        Text("Periodo ${subject.period} · ${subject.cutCount} cortes")
                        if (subject.code.isNotBlank()) Text("Código ${subject.code}")
                        if (subject.description.isNotBlank()) Text(subject.description)
                    }
                }
            }
            item {
                Column {
                    FilledTonalButton(onClick = { nav.navigate("cuts/$subjectId") }, modifier = Modifier.fillMaxWidth()) { Text("Cortes y actas") }
                    OutlinedButton(onClick = { nav.navigate("schedule") }, modifier = Modifier.fillMaxWidth()) { Text("Horario semanal") }
                }
            }
            item { SectionTitle("Grupos") }
            if (groups.isEmpty()) item { EmptyState("Crea un grupo para agregar estudiantes.") }
            items(groups, key = { it.id }) { g ->
                InfoCard("Grupo ${g.name}", "${g.studentCount} estudiante(s)", onClick = { nav.navigate("group/${g.id}") }) {
                    IconButton(onClick = { groupForm = GroupEntity(g.id, subjectId, g.name) }) { Icon(Icons.Default.Edit, "Renombrar grupo") }
                    IconButton(onClick = { groupToDelete = g }) { Icon(Icons.Default.Delete, "Eliminar grupo") }
                }
            }
        }
    }

    if (editing && subject != null) SubjectDialog(vm, subject) { editing = false }
    if (deleting && subject != null) {
        ConfirmDialog(
            "¿Eliminar ${subject.name}?",
            "Se borrarán sus ${subject.groupCount} grupo(s) con las matrículas, TODA la asistencia, los horarios y los cortes. Eventos, tareas, apuntes y documentos quedan como generales. No se puede deshacer.",
            "Eliminar definitivamente",
            onConfirm = { vm.launchSafe { vm.repo.deleteSubject(subjectId) }; back() },
            onDismiss = { deleting = false },
        )
    }
    groupForm?.let { form ->
        FormDialog(
            if (form.id == 0L) "Nuevo grupo" else "Renombrar grupo",
            listOf(Field("Nombre del grupo", form.name)),
            onSave = { v -> vm.launchSafe("Grupo guardado") { vm.repo.saveGroup(form.copy(name = v[0])) } },
            onDismiss = { groupForm = null },
        )
    }
    groupToDelete?.let { g ->
        ConfirmDialog(
            "¿Eliminar grupo ${g.name}?",
            "Se borrarán sus matrículas, horarios y TODA su asistencia. Los datos personales de los estudiantes se conservan. No se puede deshacer.",
            "Eliminar definitivamente",
            onConfirm = { vm.launchSafe("Grupo eliminado") { vm.repo.deleteGroup(g.id) } },
            onDismiss = { groupToDelete = null },
        )
    }
}
