package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aulapro.data.NoteEntity

@Composable
fun NotesScreen(main: MainViewModel, planner: PlannerViewModel, back: () -> Unit) {
    val subjects by main.subjects.collectAsStateWithLifecycle()
    val notes by planner.notes.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<NoteEntity?>(null) }
    var deleting by remember { mutableStateOf<NoteEntity?>(null) }
    val visible = notes.filter { filter == null || it.subjectId == filter }

    Screen(
        "Apuntes", planner, onBack = back,
        fab = {
            FloatingActionButton(onClick = { editing = NoteEntity(title = "", subjectId = filter) }) { Icon(Icons.Default.Add, "Nuevo apunte") }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SubjectPicker(subjects, filter, emptyLabel = "Todas") { filter = it } }
            if (visible.isEmpty()) item { EmptyState("No hay apuntes.") }
            items(visible, key = { it.id }) { note ->
                val subject = subjects.firstOrNull { it.id == note.subjectId }?.name ?: "General"
                InfoCard(note.title, "$subject\n${note.body.take(100)}", onClick = { editing = note }) {
                    IconButton(onClick = { deleting = note }) { Icon(Icons.Default.Delete, "Eliminar") }
                }
            }
        }
    }
    editing?.let { initial ->
        var note by remember(initial) { mutableStateOf(initial) }
        EditorDialog(
            if (initial.id == 0L) "Nuevo apunte" else "Apunte",
            if (note.title.isBlank() && note.body.isBlank()) "Escribe algo" else null,
            onSave = { val result = note; planner.launchSafe("Apunte guardado") { planner.repo.saveNote(result) } },
            onDismiss = { editing = null },
        ) {
            TextInput("Título", note.title) { note = note.copy(title = it) }
            TextInput("Contenido", note.body, 6) { note = note.copy(body = it) }
            SubjectPicker(subjects, note.subjectId) { note = note.copy(subjectId = it) }
        }
    }
    deleting?.let { note ->
        ConfirmDialog(
            "¿Eliminar apunte?", note.title, "Eliminar",
            onConfirm = { planner.launchSafe { planner.repo.deleteNote(note.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
fun DocumentsScreen(main: MainViewModel, planner: PlannerViewModel, back: () -> Unit) {
    val subjects by main.subjects.collectAsStateWithLifecycle()
    val documents by planner.documents.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<Long?>(null) }

    Screen("Documentos", planner, onBack = back) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SubjectPicker(subjects, filter, emptyLabel = "Todas") { filter = it } }
            item {
                DocumentList(main, planner, documents.filter { filter == null || it.subjectId == filter }, subjectId = filter)
            }
        }
    }
}
