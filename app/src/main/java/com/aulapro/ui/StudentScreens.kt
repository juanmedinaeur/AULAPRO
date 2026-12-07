package com.aulapro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.EnrolledStudent
import com.aulapro.data.StudentEntity
import com.aulapro.domain.StudentRules
import com.aulapro.files.Reports

private fun studentFields(s: StudentEntity?) = listOf(
    Field("Nombre completo", s?.fullName.orEmpty()),
    Field("Identificación / ID institucional", s?.institutionalId.orEmpty()),
    Field("Correo electrónico", s?.email.orEmpty(), KeyboardType.Email),
    Field("Teléfono", s?.phone.orEmpty(), KeyboardType.Phone),
)

private fun matches(query: String, name: String, id: String?): Boolean {
    val words = StudentRules.nameKey(query).split(" ")
    val haystack = StudentRules.nameKey(name) + " " + id.orEmpty().lowercase()
    return words.all { it in haystack }
}

@Composable
fun StudentsScreen(vm: MainViewModel, nav: NavHostController, back: () -> Unit) {
    val students by vm.students.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val visible = students.filter { matches(query, it.fullName, it.institutionalId) }
    Screen("Estudiantes", vm, onBack = back) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                OutlinedTextField(query, { query = it }, label = { Text("Buscar por nombre o ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (students.isEmpty()) item { EmptyState("Agrega o importa estudiantes desde un grupo.") }
            items(visible, key = { it.id }) { s ->
                InfoCard(s.fullName, s.institutionalId ?: "Sin ID", onClick = { nav.navigate("student/${s.id}") })
            }
        }
    }
}

@Composable
fun StudentScreen(vm: MainViewModel, nav: NavHostController, studentId: Long, back: () -> Unit) {
    val students by vm.students.collectAsStateWithLifecycle()
    val student = students.firstOrNull { it.id == studentId }
    val enrollments by remember(studentId) { vm.repo.enrollmentsOf(studentId) }.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Screen(
        "Estudiante", vm, onBack = back,
        actions = {
            IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "Editar") }
            if (enrollments.isEmpty()) IconButton(onClick = { deleting = true }) { Icon(Icons.Default.Delete, "Eliminar") }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (student != null) {
                item {
                    Column {
                        Text(student.fullName, style = MaterialTheme.typography.headlineSmall)
                        Text("ID: ${student.institutionalId ?: "—"}")
                        Text("Correo: ${student.email.ifBlank { "—" }}")
                        Text("Teléfono: ${student.phone.ifBlank { "—" }}")
                    }
                }
            }
            item { SectionTitle("Matrículas (toca para ver asistencia)") }
            items(enrollments, key = { it.enrollmentId }) { e ->
                InfoCard(
                    e.subjectName,
                    "Grupo ${e.groupName} · ${e.period}" + if (e.active) "" else " · Retirado",
                    onClick = { nav.navigate("history/${e.groupId}/${e.enrollmentId}") },
                )
            }
        }
    }

    if (editing && student != null) {
        FormDialog("Editar estudiante", studentFields(student), onSave = { v ->
            vm.launchSafe("Datos actualizados") {
                vm.repo.updateStudent(student.copy(fullName = v[0], institutionalId = v[1], email = v[2], phone = v[3]))
            }
        }, onDismiss = { editing = false })
    }
    if (deleting && student != null) {
        ConfirmDialog(
            "¿Eliminar estudiante?", "Se borrarán los datos de ${student.fullName}.", "Eliminar",
            onConfirm = { vm.launchSafe { vm.repo.deleteStudent(student) }; back() },
            onDismiss = { deleting = false },
        )
    }
}

@Composable
fun GroupScreen(vm: MainViewModel, nav: NavHostController, groupId: Long, back: () -> Unit) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    val group = groups.firstOrNull { it.id == groupId }
    val enrolled by remember(groupId) { vm.repo.enrolled(groupId) }.collectAsStateWithLifecycle(emptyList())
    val allStudents by vm.students.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var withdrawing by remember { mutableStateOf<EnrolledStudent?>(null) }
    val active = enrolled.filter { it.active }
    val withdrawn = enrolled.filterNot { it.active }

    Screen(
        group?.let { "${it.subjectName} · ${it.name}" } ?: "Grupo", vm, onBack = back,
        actions = {
            ExportMenu(vm, "Estudiantes ${group?.subjectName.orEmpty()} ${group?.name.orEmpty()}") {
                listOf(Reports.studentList(active.map { it.toData() }))
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(onClick = { nav.navigate("take/$groupId") }, modifier = Modifier.fillMaxWidth()) { Text("Tomar asistencia") }
                    FilledTonalButton(onClick = { nav.navigate("groupHistory/$groupId") }, modifier = Modifier.fillMaxWidth()) { Text("Historial y fallas") }
                    OutlinedButton(onClick = { nav.navigate("import/$groupId") }, modifier = Modifier.fillMaxWidth()) { Text("Importar Excel o CSV") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) { Text("Nuevo") }
                        OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) { Text("Ya registrado") }
                    }
                }
            }
            item { SectionTitle("Estudiantes (${active.size})") }
            if (active.isEmpty()) item { EmptyState("Este grupo no tiene estudiantes.") }
            items(active, key = { it.enrollmentId }) { s ->
                InfoCard(s.fullName, s.institutionalId ?: "Sin ID", onClick = { nav.navigate("student/${s.studentId}") }) {
                    TextButton(onClick = { withdrawing = s }) { Text("Retirar") }
                }
            }
            if (withdrawn.isNotEmpty()) {
                item { SectionTitle("Retirados (historial conservado)") }
                items(withdrawn, key = { it.enrollmentId }) { s ->
                    InfoCard(s.fullName, s.institutionalId ?: "Sin ID", onClick = { nav.navigate("student/${s.studentId}") }) {
                        TextButton(onClick = { vm.launchSafe { vm.repo.setEnrollmentActive(s.enrollmentId, true) } }) { Text("Reactivar") }
                    }
                }
            }
        }
    }

    if (adding) {
        FormDialog("Nuevo estudiante", studentFields(null), onSave = { v ->
            vm.launchSafe("Estudiante matriculado") {
                vm.repo.addStudent(StudentEntity(fullName = v[0], institutionalId = v[1], email = v[2], phone = v[3]), groupId)
            }
        }, onDismiss = { adding = false })
    }
    if (picking) {
        var query by remember { mutableStateOf("") }
        val taken = active.map { it.studentId }.toSet()
        val options = allStudents.filter { it.id !in taken && matches(query, it.fullName, it.institutionalId) }
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Matricular registrado") },
            text = {
                Column {
                    OutlinedTextField(query, { query = it }, label = { Text("Buscar") }, singleLine = true)
                    LazyColumn(Modifier.heightIn(max = 300.dp)) {
                        items(options, key = { it.id }) { s ->
                            ListItem(
                                headlineContent = { Text(s.fullName) },
                                supportingContent = { Text(s.institutionalId ?: "Sin ID") },
                                modifier = Modifier.clickable {
                                    picking = false
                                    vm.launchSafe("Estudiante matriculado") { vm.repo.enrollExisting(s.id, groupId) }
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = false }) { Text("Cerrar") } },
        )
    }
    withdrawing?.let { s ->
        ConfirmDialog(
            "¿Retirar del grupo?", "${s.fullName} dejará de aparecer en la lista. Su historial de asistencia se conserva.", "Retirar",
            onConfirm = { vm.launchSafe { vm.repo.setEnrollmentActive(s.enrollmentId, false) } },
            onDismiss = { withdrawing = null },
        )
    }
}
