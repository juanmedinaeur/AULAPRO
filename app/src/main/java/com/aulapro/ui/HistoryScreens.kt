package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.AttendanceRow
import com.aulapro.data.SessionEntity
import com.aulapro.domain.AttendanceCalculator
import com.aulapro.domain.AttendanceStatus
import com.aulapro.domain.DateRange
import com.aulapro.files.Reports
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun GroupHistoryScreen(vm: MainViewModel, nav: NavHostController, groupId: Long, back: () -> Unit) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    val group = groups.firstOrNull { it.id == groupId }
    val students by remember(groupId) { vm.repo.enrolled(groupId) }.collectAsStateWithLifecycle(emptyList())
    val rows by remember(groupId) { vm.repo.groupAttendance(groupId) }.collectAsStateWithLifecycle(emptyList())
    val sessions by remember(groupId) { vm.repo.sessions(groupId) }.collectAsStateWithLifecycle(emptyList())
    var range by remember { mutableStateOf(DateRange()) }
    var toDelete by remember { mutableStateOf<SessionEntity?>(null) }
    val data = attendanceByStudent(students, rows)

    Screen(
        "Historial ${group?.name.orEmpty()}", vm, onBack = back,
        actions = {
            ExportMenu(vm, "Asistencia ${group?.subjectName.orEmpty()} ${group?.name.orEmpty()}") {
                Reports.groupAttendance(data.map { it.second }, range)
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { RangeFilter(range) { range = it } }
            item { SectionTitle("Fallas por estudiante") }
            if (data.isEmpty()) item { EmptyState("No hay estudiantes.") }
            items(data, key = { "s${it.first.enrollmentId}" }) { (s, attendance) ->
                val t = AttendanceCalculator.totals(attendance.entries, range)
                InfoCard(
                    s.fullName,
                    "${t.sessions} clase(s) · ${t.late} tarde · ${t.absent} ausente",
                    onClick = { nav.navigate("history/$groupId/${s.enrollmentId}") },
                ) { Text("${t.absences}", style = MaterialTheme.typography.headlineSmall) }
            }
            item { SectionTitle("Clases registradas") }
            val visible = sessions.filter { LocalDate.ofEpochDay(it.epochDay) in range }
            if (visible.isEmpty()) item { EmptyState("No hay clases en este rango.") }
            items(visible, key = { "c${it.id}" }) { session ->
                InfoCard(
                    LocalDate.ofEpochDay(session.epochDay).pretty(), "Toca para ver o corregir",
                    onClick = { nav.navigate("take/$groupId?day=${session.epochDay}") },
                ) {
                    IconButton(onClick = { toDelete = session }) { Icon(Icons.Default.Delete, "Eliminar clase") }
                }
            }
        }
    }

    toDelete?.let { session ->
        ConfirmDialog(
            "¿Eliminar esta clase?",
            "Se borrará la asistencia del ${LocalDate.ofEpochDay(session.epochDay).pretty()} y su historial de cambios. No se puede deshacer.",
            "Eliminar definitivamente",
            onConfirm = { vm.launchSafe("Clase eliminada") { vm.repo.deleteSession(session.id) } },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
fun StudentHistoryScreen(vm: MainViewModel, groupId: Long, enrollmentId: Long, back: () -> Unit) {
    val students by remember(groupId) { vm.repo.enrolled(groupId) }.collectAsStateWithLifecycle(emptyList())
    val rows by remember(groupId) { vm.repo.groupAttendance(groupId) }.collectAsStateWithLifecycle(emptyList())
    val changes by remember(enrollmentId) { vm.repo.changes(enrollmentId) }.collectAsStateWithLifecycle(emptyList())
    var range by remember { mutableStateOf(DateRange()) }
    var correcting by remember { mutableStateOf<AttendanceRow?>(null) }
    val student = students.firstOrNull { it.enrollmentId == enrollmentId }
    val mine = rows.filter { it.enrollmentId == enrollmentId }
    val entries = mine.map { it.toEntry() }
    val summary = AttendanceCalculator.summary(entries, LocalDate.now())
    val filtered = mine.filter { LocalDate.ofEpochDay(it.epochDay) in range }
    val totals = AttendanceCalculator.totals(entries, range)
    val stamp = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault())

    Screen(
        "Asistencia individual", vm, onBack = back,
        actions = {
            if (student != null) {
                ExportMenu(vm, "Historial ${student.fullName}") {
                    val data = attendanceByStudent(listOf(student), mine).map { it.second }
                    data.map { Reports.studentHistory(it, range) } + Reports.attendanceSummary(data, range)
                }
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(student?.fullName.orEmpty(), style = MaterialTheme.typography.headlineSmall) }
            item { SectionTitle("Fallas acumuladas") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TotalsCard("Semana", summary.week, Modifier.weight(1f))
                    TotalsCard("Mes", summary.month, Modifier.weight(1f))
                    TotalsCard("Semestre", summary.semester, Modifier.weight(1f))
                }
            }
            item { RangeFilter(range) { range = it } }
            item { Text("En el filtro: ${totals.absences} falla(s) · ${totals.late} tardanza(s) · ${totals.absent} ausencia(s)") }
            if (filtered.isEmpty()) item { EmptyState("No hay registros en este rango.") }
            items(filtered, key = { "r${it.recordId}" }) { row ->
                val status = AttendanceStatus.valueOf(row.status)
                InfoCard(
                    LocalDate.ofEpochDay(row.epochDay).pretty(),
                    "${status.label} · ${status.absences} falla(s)",
                    onClick = { correcting = row },
                ) { TextButton(onClick = { correcting = row }) { Text("Corregir") } }
            }
            if (changes.isNotEmpty()) {
                item { SectionTitle("Historial de cambios") }
                items(changes, key = { "h${it.id}" }) { c ->
                    Column {
                        Text(
                            "Clase ${LocalDate.ofEpochDay(c.epochDay).pretty()}: " +
                                "${AttendanceStatus.valueOf(c.oldStatus).label} → ${AttendanceStatus.valueOf(c.newStatus).label}",
                        )
                        Text(
                            "Cambiado ${stamp.format(Instant.ofEpochMilli(c.changedAt))}" + if (c.reason.isNotBlank()) " · ${c.reason}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }

    correcting?.let { row ->
        var status by remember(row.recordId) { mutableStateOf(AttendanceStatus.valueOf(row.status)) }
        var reason by remember(row.recordId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { correcting = null },
            title = { Text("Corregir ${LocalDate.ofEpochDay(row.epochDay).pretty()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AttendanceStatus.entries.forEach { option ->
                        FilterChip(selected = status == option, onClick = { status = option }, label = { Text(option.label) }, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(reason, { reason = it }, label = { Text("Motivo (opcional)") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = status
                    val why = reason
                    correcting = null
                    vm.launchSafe("Registro actualizado") { vm.repo.correctRecord(row.recordId, chosen, why) }
                }) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { correcting = null }) { Text("Cancelar") } },
        )
    }
}
