@file:OptIn(ExperimentalMaterial3Api::class)

package com.aulapro.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aulapro.data.DocumentEntity
import com.aulapro.data.GroupInfo
import com.aulapro.data.SubjectSummary
import com.aulapro.domain.DocCategory
import com.aulapro.domain.Schedule

/** Diálogo de formulario: no se cierra si hay un error, para no perder lo escrito. */
@Composable
fun EditorDialog(
    title: String,
    error: String?,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(); onDismiss() }, enabled = error == null) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun TextInput(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        minLines = lines,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun SubjectPicker(subjects: List<SubjectSummary>, selected: Long?, emptyLabel: String = "General", onSelect: (Long?) -> Unit) {
    Picker(
        "Asignatura", selected, listOf<Long?>(null) + subjects.map { it.id },
        { id -> subjects.firstOrNull { it.id == id }?.let { "${it.name} (${it.period})" } ?: emptyLabel },
        Modifier.fillMaxWidth(), onSelect,
    )
}

@Composable
fun GroupPicker(groups: List<GroupInfo>, subjectId: Long?, selected: Long?, onSelect: (Long?) -> Unit) {
    val options = groups.filter { it.subjectId == subjectId }
    if (options.isNotEmpty()) {
        Picker(
            "Grupo", selected, listOf<Long?>(null) + options.map { it.id },
            { id -> options.firstOrNull { it.id == id }?.name ?: "Todos" },
            Modifier.fillMaxWidth(), onSelect,
        )
    }
}

@Composable
fun TimeButton(label: String, minute: Int?, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text("$label: ${minute?.let { Schedule.time(it) } ?: "—"}")
    }
    if (open) {
        val state = rememberTimePickerState(
            initialHour = (minute ?: 8 * 60) / 60,
            initialMinute = (minute ?: 0) % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = { TimeInput(state) },
            confirmButton = {
                TextButton(onClick = { onPick(state.hour * 60 + state.minute); open = false }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun CheckRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onChange)
        Text(text)
    }
}

/** Lista de adjuntos con botón para añadir. Los valores iniciales dependen de la pantalla. */
@Composable
fun DocumentList(
    main: MainViewModel,
    planner: PlannerViewModel,
    documents: List<DocumentEntity>,
    subjectId: Long? = null,
    cutId: Long? = null,
    category: DocCategory = DocCategory.MATERIAL,
) {
    val context = LocalContext.current
    val subjects by main.subjects.collectAsState()
    val groups by main.groups.collectAsState()
    val cuts by planner.cuts.collectAsState()
    var pending by remember { mutableStateOf<Uri?>(null) }
    var deleting by remember { mutableStateOf<DocumentEntity?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Adjuntar archivo") }
        if (documents.isEmpty()) Text("Sin documentos.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        documents.forEach { doc ->
            val where = listOfNotNull(
                DocCategory.valueOf(doc.category).label,
                subjects.firstOrNull { it.id == doc.subjectId }?.name,
                groups.firstOrNull { it.id == doc.groupId }?.let { "Grupo ${it.name}" },
                cuts.firstOrNull { it.id == doc.cutId }?.name,
                "${(doc.size + 1023) / 1024} KB",
            ).joinToString(" · ")
            InfoCard(doc.name, where, onClick = {
                try {
                    context.startActivity(planner.repo.files.openIntent(doc))
                } catch (e: ActivityNotFoundException) {
                    planner.message.value = "No hay una app para abrir este tipo de archivo"
                } catch (e: IllegalArgumentException) {
                    planner.message.value = e.message
                }
            }) {
                IconButton(onClick = { deleting = doc }) { Icon(Icons.Default.Delete, "Eliminar documento") }
            }
        }
    }

    pending?.let { uri ->
        var chosenCategory by remember(uri) { mutableStateOf(category) }
        var chosenSubject by remember(uri) { mutableStateOf(subjectId) }
        var chosenGroup by remember(uri) { mutableStateOf<Long?>(null) }
        var chosenCut by remember(uri) { mutableStateOf(cutId) }
        EditorDialog(
            "Clasificar documento", null,
            onSave = { planner.attach(uri, chosenCategory, chosenSubject, chosenGroup, chosenCut) },
            onDismiss = { pending = null },
        ) {
            Picker("Tipo", chosenCategory, DocCategory.entries.toList(), { it.label }, Modifier.fillMaxWidth()) { chosenCategory = it }
            SubjectPicker(subjects, chosenSubject) {
                chosenSubject = it
                chosenGroup = null
                chosenCut = null
            }
            GroupPicker(groups, chosenSubject, chosenGroup) { chosenGroup = it }
            val subjectCuts = cuts.filter { it.subjectId == chosenSubject }
            if (subjectCuts.isNotEmpty()) {
                Picker(
                    "Corte", chosenCut, listOf<Long?>(null) + subjectCuts.map { it.id },
                    { id -> subjectCuts.firstOrNull { it.id == id }?.name ?: "Ninguno" },
                    Modifier.fillMaxWidth(),
                ) { chosenCut = it }
            }
        }
    }
    deleting?.let { doc ->
        ConfirmDialog(
            "¿Eliminar documento?", "Se borrará la copia de \"${doc.name}\" guardada en AulaPro.", "Eliminar",
            onConfirm = { planner.launchSafe("Documento eliminado") { planner.repo.deleteDocument(doc) } },
            onDismiss = { deleting = null },
        )
    }
}
