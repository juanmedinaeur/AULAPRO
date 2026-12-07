package com.aulapro.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aulapro.data.AulaRepository
import com.aulapro.data.ImportResult
import com.aulapro.domain.ColumnMapping
import com.aulapro.domain.ImportAction
import com.aulapro.domain.ImportKind
import com.aulapro.domain.ImportRow
import com.aulapro.domain.KnownStudent
import com.aulapro.domain.StudentImporter
import com.aulapro.files.Csv
import com.aulapro.files.TextSheet
import com.aulapro.files.Xlsx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class ImportState(
    val busy: Boolean = false,
    val sheets: List<TextSheet> = emptyList(),
    val sheet: Int = 0,
    val headerRow: Int = 0,
    val mapping: ColumnMapping = ColumnMapping(),
    val rows: List<ImportRow> = emptyList(),
    val updateContacts: Boolean = false,
    val result: ImportResult? = null,
) {
    val table get() = sheets.getOrNull(sheet)?.rows.orEmpty()
    val headers: List<String>
        get() {
            val width = table.maxOfOrNull { it.size } ?: 0
            return List(width) { i -> table.getOrNull(headerRow)?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: "Columna ${i + 1}" }
        }
}

private fun readSheets(context: Context, uri: Uri): List<TextSheet> {
    val max = 10 * 1024 * 1024
    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)) { "No se pudo abrir el archivo" }.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= max) { "El archivo supera 10 MB" }
        }
        out.toByteArray()
    }
    require(bytes.isNotEmpty()) { "El archivo está vacío" }
    val isZip = bytes.size > 1 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    require(bytes[0] != 0xD0.toByte()) { "Es un Excel antiguo (.xls) o protegido. Guárdalo como .xlsx." }
    val sheets = if (isZip) Xlsx.read(bytes.inputStream()) else listOf(TextSheet("CSV", Csv.parse(Csv.decode(bytes))))
    require(sheets.any { it.rows.isNotEmpty() }) { "El archivo no tiene datos" }
    return sheets
}

class ImportViewModel(private val repo: AulaRepository, private val groupId: Long) : BaseViewModel() {
    val state = MutableStateFlow(ImportState())
    private var analysis: Job? = null

    fun load(context: Context, uri: Uri) = launchSafe {
        state.value = ImportState(busy = true)
        try {
            val sheets = withContext(Dispatchers.IO) { readSheets(context.applicationContext, uri) }
            state.value = ImportState(sheets = sheets)
            selectSheet(sheets.indexOfFirst { it.rows.isNotEmpty() })
        } catch (e: Exception) {
            state.value = ImportState()
            throw e
        }
    }

    fun selectSheet(index: Int) {
        state.update { it.copy(sheet = index) }
        selectHeader(StudentImporter.guessHeaderRow(state.value.table))
    }

    fun selectHeader(row: Int) {
        state.update { it.copy(headerRow = row, mapping = StudentImporter.guessMapping(it.table.getOrNull(row).orEmpty())) }
        analyze()
    }

    fun setMapping(mapping: ColumnMapping) {
        state.update { it.copy(mapping = mapping) }
        analyze()
    }

    private fun analyze() {
        analysis?.cancel()
        val s = state.value
        state.update { it.copy(rows = emptyList(), result = null) }
        if (s.mapping.name == null && s.mapping.lastName == null) return
        analysis = viewModelScope.launch {
            val known = repo.studentsNow().map { KnownStudent(it.id, it.fullName, it.institutionalId, it.email) }
            val rows = withContext(Dispatchers.Default) { StudentImporter.analyze(s.table, s.headerRow, s.mapping, known) }
            state.update { it.copy(rows = rows) }
        }
    }

    fun setAction(line: Int, action: ImportAction) =
        state.update { s -> s.copy(rows = s.rows.map { if (it.line == line) it.withAction(action) else it }) }

    fun setUpdateContacts(value: Boolean) = state.update { it.copy(updateContacts = value) }

    fun apply() {
        val s = state.value
        if (s.busy || s.rows.isEmpty()) return
        state.update { it.copy(busy = true) }
        launchSafe {
            try {
                val result = repo.applyImport(groupId, s.rows, s.updateContacts)
                state.value = ImportState(result = result)
            } finally {
                state.update { it.copy(busy = false) }
            }
        }
    }
}

@Composable
fun ImportScreen(repo: AulaRepository, groupId: Long, back: () -> Unit) {
    val vm: ImportViewModel = viewModel(factory = viewModelFactory { initializer { ImportViewModel(repo, groupId) } })
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var filter by remember { mutableStateOf<ImportKind?>(null) }
    var confirming by remember { mutableStateOf(false) }
    // Muchos proveedores informan mal el tipo MIME; el contenido se valida al leer.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.load(context, uri)
    }
    val toImport = state.rows.count { it.action != ImportAction.SKIP }

    Screen(
        "Importar estudiantes", vm, onBack = back,
        bottomBar = {
            if (state.rows.isNotEmpty()) {
                Surface(tonalElevation = 3.dp) {
                    Button(
                        onClick = { confirming = true },
                        enabled = toImport > 0 && !state.busy,
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                    ) { Text("Importar $toImport fila(s)") }
                }
            }
        },
    ) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
                    Text("Elegir archivo .xlsx o .csv")
                }
            }
            if (state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.result?.let { r ->
                item {
                    Text("Importación terminada: ${r.created} creado(s), ${r.enrolled} matriculado(s), ${r.updated} actualizado(s), ${r.skipped} omitido(s).")
                }
            }
            if (state.sheets.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (state.sheets.size > 1) {
                            Picker("Hoja", state.sheet, state.sheets.indices.toList(), { state.sheets[it].name }, Modifier.fillMaxWidth()) { vm.selectSheet(it) }
                        }
                        val headerOptions = state.table.indices.take(30).filter { i -> state.table[i].any { it.isNotBlank() } }
                        Picker("Encabezados en fila", state.headerRow, headerOptions, { "${it + 1}" }, Modifier.fillMaxWidth()) { vm.selectHeader(it) }
                        SectionTitle("Correspondencia de columnas")
                        val columns: List<Int?> = listOf<Int?>(null) + state.headers.indices.toList()
                        val label: (Int?) -> String = { if (it == null) "(ninguna)" else state.headers.getOrElse(it) { "?" } }
                        val m = state.mapping
                        Picker("Nombre", m.name, columns, label, Modifier.fillMaxWidth()) { vm.setMapping(m.copy(name = it)) }
                        Picker("Apellidos (si van aparte)", m.lastName, columns, label, Modifier.fillMaxWidth()) { vm.setMapping(m.copy(lastName = it)) }
                        Picker("Identificación", m.id, columns, label, Modifier.fillMaxWidth()) { vm.setMapping(m.copy(id = it)) }
                        Picker("Correo", m.email, columns, label, Modifier.fillMaxWidth()) { vm.setMapping(m.copy(email = it)) }
                        Picker("Teléfono", m.phone, columns, label, Modifier.fillMaxWidth()) { vm.setMapping(m.copy(phone = it)) }
                        if (m.name == null && m.lastName == null) Text("Elige la columna del nombre para ver la vista previa.", color = MaterialTheme.colorScheme.error)
                        if (m.id == null) Text("Sin columna de ID los duplicados solo se detectan por nombre o correo.")
                    }
                }
            }
            if (state.rows.isNotEmpty()) {
                item { SectionTitle("Vista previa") }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { FilterChip(filter == null, { filter = null }, label = { Text("Todos ${state.rows.size}") }) }
                        items(ImportKind.entries.toList()) { kind ->
                            FilterChip(filter == kind, { filter = kind }, label = { Text("${kind.label} ${state.rows.count { it.kind == kind }}") })
                        }
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(state.updateContacts, { vm.setUpdateContacts(it) })
                        Text("Reemplazar correo y teléfono ya guardados")
                    }
                }
                items(state.rows.filter { filter == null || it.kind == filter }, key = { it.line }) { row ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(row.data.fullName.ifBlank { "(sin nombre)" }, style = MaterialTheme.typography.titleMedium)
                            Text("Fila ${row.line} · ID ${row.data.institutionalId ?: "—"} · ${row.kind.label}")
                            val contact = listOf(row.data.email, row.data.phone).filter { it.isNotBlank() }.joinToString(" · ")
                            if (contact.isNotEmpty()) Text(contact, style = MaterialTheme.typography.bodySmall)
                            if (row.message.isNotEmpty()) Text(row.message, color = MaterialTheme.colorScheme.error)
                            if (row.choices.size > 1) {
                                Picker("Acción", row.action, row.choices, { it.label }) { vm.setAction(row.line, it) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirming) {
        ConfirmDialog(
            "Confirmar importación",
            "Se procesarán $toImport fila(s) y se omitirán ${state.rows.size - toImport}. No se borra ningún estudiante ni historial." +
                if (state.updateContacts) " Se reemplazarán datos de contacto existentes." else "",
            "Importar",
            onConfirm = { vm.apply() },
            onDismiss = { confirming = false },
        )
    }
}
