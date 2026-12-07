package com.aulapro.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.navigation.NavHostController
import com.aulapro.domain.Schedule
import com.aulapro.notifications.ReminderSettings
import com.aulapro.notifications.Reminders

@Composable
fun MoreScreen(vm: MainViewModel, nav: NavHostController) {
    Screen("Más", vm) { modifier ->
        LazyColumn(modifier, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { InfoCard("Estudiantes", "Buscar y ver matrículas", onClick = { nav.navigate("students") }) }
            item { InfoCard("Horario semanal", "Clases habituales y salones", onClick = { nav.navigate("schedule") }) }
            item { InfoCard("Pendientes", "Tareas docentes", onClick = { nav.navigate("tasks") }) }
            item { InfoCard("Apuntes", "Notas rápidas", onClick = { nav.navigate("notes") }) }
            item { InfoCard("Documentos", "Archivos por asignatura, grupo y corte", onClick = { nav.navigate("documents") }) }
            item { InfoCard("Avisos", "Recordatorio diario", onClick = { nav.navigate("settings") }) }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, back: () -> Unit) {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(Reminders.settings(context)) }

    fun update(new: ReminderSettings) {
        settings = new
        Reminders.save(context.applicationContext, new)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) update(settings.copy(enabled = true)) else vm.message.value = "Sin permiso no se pueden mostrar avisos"
    }

    Screen("Avisos", vm, onBack = back) { modifier ->
        Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Aviso diario silencioso", modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = { on ->
                        val allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
                        if (on && !allowed && Build.VERSION.SDK_INT >= 33) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            update(settings.copy(enabled = on))
                            if (on && !allowed) vm.message.value = "Activa las notificaciones de AulaPro en los ajustes del teléfono"
                        }
                    },
                )
            }
            Picker("Hora aproximada", settings.hour, (5..22).toList(), { Schedule.time(it * 60) }, Modifier.fillMaxWidth()) {
                update(settings.copy(hour = it))
            }
            Picker("Anticipación", settings.daysAhead, listOf(0, 1, 2, 3, 7), { if (it == 0) "El mismo día" else "$it día(s) antes" }, Modifier.fillMaxWidth()) {
                update(settings.copy(daysAhead = it))
            }
            Text(
                "Incluye eventos marcados para avisar, inicios y cierres de corte y tareas por vencer. " +
                    "Android puede retrasar el aviso para ahorrar batería.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
