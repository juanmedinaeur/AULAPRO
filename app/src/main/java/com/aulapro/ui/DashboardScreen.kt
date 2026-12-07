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
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun DashboardScreen(vm: MainViewModel, nav: NavHostController) {
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val students by vm.students.collectAsStateWithLifecycle()
    val today by vm.groupsWithClassToday.collectAsStateWithLifecycle()
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    val date = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", spanish).format(LocalDate.now())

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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { nav.openTab("attendance") }, modifier = Modifier.weight(1f)) { Text("Asistencia") }
                    FilledTonalButton(onClick = { nav.openTab("students") }, modifier = Modifier.weight(1f)) { Text("Estudiantes") }
                }
            }
            val registered = groups.filter { it.id in today }
            if (registered.isNotEmpty()) {
                item { SectionTitle("Asistencia registrada hoy") }
                items(registered, key = { "t${it.id}" }) { g ->
                    InfoCard(g.subjectName, "Grupo ${g.name}", onClick = { nav.navigate("take/${g.id}") })
                }
            }
            item { SectionTitle("Mis asignaturas") }
            if (subjects.isEmpty()) {
                item {
                    EmptyState("Aún no hay asignaturas.")
                    Button(onClick = { nav.openTab("subjects") }, modifier = Modifier.fillMaxWidth()) { Text("Crear la primera") }
                }
            }
            items(subjects, key = { it.id }) { s ->
                InfoCard(s.name, "${s.period} · ${s.groupCount} grupo(s) · ${s.studentCount} estudiante(s)", onClick = { nav.navigate("subject/${s.id}") })
            }
        }
    }
}
