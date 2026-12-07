package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.aulapro.data.CutEntity
import com.aulapro.data.EventEntity
import com.aulapro.domain.CutRules
import com.aulapro.domain.DocCategory
import com.aulapro.domain.EventType
import java.time.LocalDate

private fun day(value: Long?): LocalDate? = value?.let { LocalDate.ofEpochDay(it) }

private fun cutSummary(cut: CutEntity): String {
    val weight = if (cut.weight > 0) CutRules.percent(cut.weight) else "Sin porcentaje"
    val dates = "${day(cut.startDay)?.pretty() ?: "sin inicio"} → ${day(cut.endDay)?.pretty() ?: "sin cierre"}"
    return "$weight\n$dates"
}

@Composable
private fun CutDialog(planner: PlannerViewModel, cuts: List<CutEntity>, initial: CutEntity, onDismiss: () -> Unit) {
    var cut by remember { mutableStateOf(initial) }
    var weight by remember { mutableStateOf(if (initial.weight > 0) CutRules.percent(initial.weight).removeSuffix(" %") else "") }
    val parsed = CutRules.parseWeight(weight)
    val others = cuts.filter { it.subjectId == cut.subjectId && it.id != cut.id }.map { it.weight }
    EditorDialog(
        if (initial.id == 0L) "Nuevo corte" else "Editar corte",
        CutRules.error(cut.name, parsed, others, day(cut.startDay), day(cut.endDay)),
        onSave = {
            val result = cut.copy(weight = parsed ?: 0.0)
            planner.launchSafe("Corte guardado") { planner.repo.saveCut(result) }
        },
        onDismiss = onDismiss,
    ) {
        TextInput("Nombre", cut.name) { cut = cut.copy(name = it) }
        TextInput("Porcentaje (%)", weight) { weight = it }
        DateButton("Inicio", day(cut.startDay), Modifier.fillMaxWidth()) { cut = cut.copy(startDay = it.toEpochDay()) }
        DateButton("Cierre", day(cut.endDay), Modifier.fillMaxWidth()) { cut = cut.copy(endDay = it.toEpochDay()) }
        TextInput("Observaciones", cut.notes, 3) { cut = cut.copy(notes = it) }
    }
}

@Composable
fun CutsScreen(main: MainViewModel, planner: PlannerViewModel, nav: NavHostController, subjectId: Long, back: () -> Unit) {
    val subjects by main.subjects.collectAsStateWithLifecycle()
    val allCuts by planner.cuts.collectAsStateWithLifecycle()
    val documents by planner.documents.collectAsStateWithLifecycle()
    val subject = subjects.firstOrNull { it.id == subjectId }
    val cuts = allCuts.filter { it.subjectId == subjectId }
    var editing by remember { mutableStateOf<CutEntity?>(null) }
    val status = CutRules.status(cuts.map { it.weight })

    Screen("Cortes y actas", planner, onBack = back) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text(subject?.name.orEmpty(), style = MaterialTheme.typography.headlineSmall) }
            if (cuts.isNotEmpty()) {
                item { Text(status.message, color = if (status.complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) }
            }
            if (subject != null && cuts.size < subject.cutCount) {
                item {
                    Button(
                        onClick = { planner.launchSafe { planner.repo.createCuts(subjectId, subject.cutCount) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Crear los ${subject.cutCount - cuts.size} corte(s) que faltan") }
                }
            }
            items(cuts, key = { it.id }) { cut ->
                InfoCard(cut.name, cutSummary(cut), onClick = { nav.navigate("cut/${cut.id}") }) {
                    IconButton(onClick = { editing = cut }) { Icon(Icons.Default.Edit, "Editar corte") }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val position = (cuts.maxOfOrNull { it.position } ?: 0) + 1
                        editing = CutEntity(subjectId = subjectId, position = position, name = "Corte $position")
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Añadir otro corte") }
            }
            item { SectionTitle("Actas de concertación") }
            item {
                DocumentList(
                    main, planner,
                    documents.filter { it.subjectId == subjectId && it.category == DocCategory.ACT.name },
                    subjectId = subjectId, category = DocCategory.ACT,
                )
            }
        }
    }
    editing?.let { CutDialog(planner, allCuts, it) { editing = null } }
}

@Composable
fun CutScreen(main: MainViewModel, planner: PlannerViewModel, cutId: Long, back: () -> Unit) {
    val groups by main.groups.collectAsStateWithLifecycle()
    val subjects by main.subjects.collectAsStateWithLifecycle()
    val cuts by planner.cuts.collectAsStateWithLifecycle()
    val events by planner.events.collectAsStateWithLifecycle()
    val documents by planner.documents.collectAsStateWithLifecycle()
    val cut = cuts.firstOrNull { it.id == cutId }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var event by remember { mutableStateOf<EventEntity?>(null) }

    Screen(
        cut?.name ?: "Corte", planner, onBack = back,
        actions = {
            IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "Editar corte") }
            IconButton(onClick = { deleting = true }) { Icon(Icons.Default.Delete, "Eliminar corte") }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cut != null) {
                item { Text(cutSummary(cut)) }
                if (cut.notes.isNotBlank()) {
                    item { SectionTitle("Observaciones") }
                    item { Text(cut.notes) }
                }
                item { SectionTitle("Actividades, exámenes y fechas") }
                items(events.filter { it.cutId == cutId }, key = { it.id }) { e ->
                    InfoCard(
                        e.title,
                        "${EventType.valueOf(e.type).label} · ${LocalDate.ofEpochDay(e.epochDay).pretty()}",
                        onClick = { event = e },
                    )
                }
                item {
                    OutlinedButton(
                        onClick = {
                            event = EventEntity(
                                title = "", type = EventType.ACTIVITY.name, subjectId = cut.subjectId, cutId = cut.id,
                                epochDay = cut.startDay ?: LocalDate.now().toEpochDay(),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Añadir actividad, examen o fecha") }
                }
                item { SectionTitle("Documentos del corte") }
                item {
                    DocumentList(main, planner, documents.filter { it.cutId == cutId }, subjectId = cut.subjectId, cutId = cut.id)
                }
            }
        }
    }
    if (editing && cut != null) CutDialog(planner, cuts, cut) { editing = false }
    if (deleting && cut != null) {
        ConfirmDialog(
            "¿Eliminar ${cut.name}?",
            "Se borran sus fechas, porcentaje y observaciones. Las actividades y documentos se conservan sin corte.",
            "Eliminar",
            onConfirm = { planner.launchSafe { planner.repo.deleteCut(cut.id) }; back() },
            onDismiss = { deleting = false },
        )
    }
    event?.let { EventDialog(planner, subjects, groups, it) { event = null } }
}
