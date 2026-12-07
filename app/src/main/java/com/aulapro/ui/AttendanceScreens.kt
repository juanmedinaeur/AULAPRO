package com.aulapro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import com.aulapro.data.AulaRepository
import com.aulapro.data.EnrolledStudent
import com.aulapro.domain.AttendanceStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TakeState(
    val date: LocalDate,
    val loading: Boolean = true,
    val saved: Boolean = false,
    val students: List<EnrolledStudent> = emptyList(),
    val marks: Map<Long, AttendanceStatus> = emptyMap(),
    val dirty: Boolean = false,
)

class TakeAttendanceViewModel(
    private val repo: AulaRepository,
    private val groupId: Long,
    initialDate: LocalDate,
) : BaseViewModel() {
    val state = MutableStateFlow(TakeState(initialDate))
    private var loading: Job? = null

    fun load(date: LocalDate = state.value.date) {
        if (date.isAfter(LocalDate.now())) {
            message.value = "No se puede registrar asistencia de una fecha futura"
            return
        }
        loading?.cancel()
        state.value = TakeState(date)
        loading = viewModelScope.launch {
            val all = repo.enrolled(groupId).first()
            val (session, records) = repo.loadSession(groupId, date.toEpochDay())
            // Clase nueva: todos presentes. Clase guardada: solo lo registrado, sin inventar nada.
            val marks = if (session == null) {
                all.filter { it.active }.associate { it.enrollmentId to AttendanceStatus.PRESENT }
            } else {
                records.associate { it.enrollmentId to AttendanceStatus.valueOf(it.status) }
            }
            val students = all.filter { it.active || it.enrollmentId in marks }
            state.value = TakeState(date, loading = false, saved = session != null, students = students, marks = marks)
        }
    }

    fun mark(enrollmentId: Long, status: AttendanceStatus) =
        state.update { it.copy(marks = it.marks + (enrollmentId to status), dirty = true) }

    fun save() {
        val s = state.value
        if (s.loading) return
        launchSafe("Asistencia guardada") {
            repo.saveAttendance(groupId, s.date.toEpochDay(), s.marks)
            load(s.date)
        }
    }
}

@Composable
fun TakeAttendanceScreen(main: MainViewModel, groupId: Long, initialDate: LocalDate, back: () -> Unit) {
    val vm: TakeAttendanceViewModel = viewModel(
        factory = viewModelFactory { initializer { TakeAttendanceViewModel(main.repo, groupId, initialDate) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val groups by main.groups.collectAsStateWithLifecycle()
    val group = groups.firstOrNull { it.id == groupId }
    var leaving by remember { mutableStateOf(false) }
    var changingTo by remember { mutableStateOf<LocalDate?>(null) }
    // Recarga al volver a la pantalla, sin pisar cambios sin guardar.
    LaunchedEffect(Unit) { if (!state.dirty) vm.load() }
    val tryBack: () -> Unit = { if (state.dirty) { leaving = true } else { back() } }
    BackHandler(enabled = state.dirty) { leaving = true }

    Screen(
        group?.let { "${it.subjectName} · ${it.name}" } ?: "Asistencia", vm, onBack = tryBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                    val count = { s: AttendanceStatus -> state.marks.values.count { it == s } }
                    Text(AttendanceStatus.entries.joinToString(" · ") { "${it.label}: ${count(it)}" })
                    Button(
                        onClick = { vm.save() },
                        enabled = !state.loading && state.marks.isNotEmpty() && (!state.saved || state.dirty),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (state.saved) "Guardar cambios" else "Guardar asistencia") }
                }
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column {
                    DateButton("Fecha", state.date, Modifier.fillMaxWidth()) {
                        if (state.dirty) { changingTo = it } else { vm.load(it) }
                    }
                    Text(if (state.saved) "Clase ya registrada: los cambios quedan en el historial." else "Clase sin guardar.")
                }
            }
            if (!state.loading && state.students.isEmpty()) item { EmptyState("Este grupo no tiene estudiantes.") }
            items(state.students, key = { it.enrollmentId }) { s ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(s.fullName, style = MaterialTheme.typography.titleMedium)
                        if (s.enrollmentId !in state.marks) Text("Sin registro en esta fecha", color = MaterialTheme.colorScheme.error)
                        StatusSelector(state.marks[s.enrollmentId]) { vm.mark(s.enrollmentId, it) }
                    }
                }
            }
        }
    }

    if (leaving) {
        ConfirmDialog("¿Salir sin guardar?", "Se perderán los cambios de esta pantalla.", "Salir", back) { leaving = false }
    }
    changingTo?.let { date ->
        ConfirmDialog("¿Cambiar de fecha?", "Se perderán los cambios sin guardar.", "Cambiar", { vm.load(date) }) { changingTo = null }
    }
}

@Composable
fun AttendanceGroupsScreen(vm: MainViewModel, nav: NavHostController) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    val today by vm.groupsWithClassToday.collectAsStateWithLifecycle()
    Screen("Asistencia", vm) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (groups.isEmpty()) item { EmptyState("Primero crea una asignatura y un grupo.") }
            items(groups, key = { it.id }) { g ->
                val done = if (g.id in today) " · Registrada hoy" else ""
                InfoCard(g.subjectName, "Grupo ${g.name} · ${g.studentCount} estudiante(s)$done", onClick = { nav.navigate("take/${g.id}") }) {
                    TextButton(onClick = { nav.navigate("groupHistory/${g.id}") }) { Text("Historial") }
                }
            }
        }
    }
}
