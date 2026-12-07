@file:OptIn(ExperimentalMaterial3Api::class)

package com.aulapro.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aulapro.domain.AttendanceStatus
import com.aulapro.domain.AttendanceTotals
import com.aulapro.domain.DateRange
import com.aulapro.files.Csv
import com.aulapro.files.Sheet
import com.aulapro.files.Xlsx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

val spanish: Locale = Locale.forLanguageTag("es-CO")
private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM yyyy", spanish)

fun LocalDate.pretty(): String = shortDate.format(this)

@Composable
fun Screen(
    title: String,
    vm: BaseViewModel,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.message.value = null
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                    }
                },
                actions = actions,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = fab,
        bottomBar = bottomBar,
    ) { padding -> content(Modifier.padding(padding).fillMaxSize()) }
}

@Composable
fun EmptyState(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
}

@Composable
fun InfoCard(title: String, subtitle: String, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            trailing()
        }
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier, detail: String = "") {
    Card(modifier) {
        Column(Modifier.padding(12.dp).fillMaxWidth()) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelLarge)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun TotalsCard(label: String, totals: AttendanceTotals, modifier: Modifier) =
    StatCard(label, totals.absences.toString(), modifier, "${totals.late} tarde · ${totals.absent} aus.")

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

data class Field(val label: String, val initial: String = "", val keyboard: KeyboardType = KeyboardType.Text)

@Composable
fun FormDialog(title: String, fields: List<Field>, onSave: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val values = remember { mutableStateListOf<String>().apply { addAll(fields.map { it.initial }) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEachIndexed { i, field ->
                    OutlinedTextField(
                        value = values[i],
                        onValueChange = { values[i] = it },
                        label = { Text(field.label) },
                        keyboardOptions = KeyboardOptions(keyboardType = field.keyboard),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(values.toList()); onDismiss() }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun <T> Picker(label: String, selected: T, options: List<T>, text: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (label.isEmpty()) text(selected) else "$label: ${text(selected)}", maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(text(option)) }, onClick = { open = false; onSelect(option) })
            }
        }
    }
}

@Composable
fun DateButton(label: String, date: LocalDate?, modifier: Modifier = Modifier, onPick: (LocalDate) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Text("$label: ${date?.pretty() ?: "—"}", maxLines = 1)
    }
    if (open) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (date ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancelar") } },
        ) { DatePicker(state) }
    }
}

@Composable
fun RangeFilter(range: DateRange, onChange: (DateRange) -> Unit) {
    val today = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val week = com.aulapro.domain.AttendanceCalculator.week(today)
            val month = com.aulapro.domain.AttendanceCalculator.month(today)
            FilterChip(selected = range == week, onClick = { onChange(week) }, label = { Text("Semana") })
            FilterChip(selected = range == month, onClick = { onChange(month) }, label = { Text("Mes") })
            FilterChip(selected = range == DateRange(), onClick = { onChange(DateRange()) }, label = { Text("Semestre") })
        }
        DateButton("Desde", range.from, Modifier.fillMaxWidth()) { onChange(range.copy(from = it)) }
        DateButton("Hasta", range.to, Modifier.fillMaxWidth()) { onChange(range.copy(to = it)) }
    }
}

@Composable
fun StatusSelector(selected: AttendanceStatus?, onSelect: (AttendanceStatus) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        AttendanceStatus.entries.forEach { status ->
            FilterChip(
                selected = selected == status,
                onClick = { onSelect(status) },
                label = { Text(status.label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = if (status == AttendanceStatus.ABSENT) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                ),
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
            )
        }
    }
}

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
private const val CSV_MIME = "text/csv"

/** Menú "Exportar" usando el selector de archivos del sistema (no requiere permisos). */
@Composable
fun ExportMenu(vm: MainViewModel, fileName: String, sheets: () -> List<Sheet>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }

    fun write(uri: Uri?) {
        val bytes = vm.pendingExport
        vm.pendingExport = null
        if (uri == null || bytes == null) return
        scope.launch {
            vm.message.value = try {
                withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                }
                "Archivo exportado"
            } catch (e: Exception) {
                "No se pudo exportar: ${e.message}"
            }
        }
    }

    val saveXlsx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { write(it) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(CSV_MIME)) { write(it) }
    val safeName = fileName.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").trim()

    Box {
        TextButton(onClick = { open = true }) { Text("Exportar") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Excel (.xlsx)") }, onClick = {
                open = false
                vm.pendingExport = Xlsx.write(sheets())
                saveXlsx.launch("$safeName.xlsx")
            })
            DropdownMenuItem(text = { Text("CSV (primera hoja)") }, onClick = {
                open = false
                vm.pendingExport = Csv.write(sheets().first().rows)
                saveCsv.launch("$safeName.csv")
            })
        }
    }
}
