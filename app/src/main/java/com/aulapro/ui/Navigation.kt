@file:OptIn(ExperimentalLayoutApi::class)

package com.aulapro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aulapro.data.AulaRepository
import java.time.LocalDate

private data class NavTab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    NavTab("home", "Inicio", Icons.Default.Home),
    NavTab("subjects", "Asignaturas", Icons.Default.School),
    NavTab("attendance", "Asistencia", Icons.Default.CheckCircle),
    NavTab("students", "Estudiantes", Icons.Default.Person),
)

fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun longArg(name: String) = navArgument(name) { type = NavType.LongType }

@Composable
fun AulaProRoot(repo: AulaRepository) {
    val nav = rememberNavController()
    val vm: MainViewModel = viewModel(factory = viewModelFactory { initializer { MainViewModel(repo) } })
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val back: () -> Unit = { nav.popBackStack() }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = route == tab.route,
                            onClick = { nav.openTab(tab.route) },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(tab.label, maxLines = 1) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable("home") { DashboardScreen(vm, nav) }
            composable("subjects") { SubjectsScreen(vm, nav) }
            composable("attendance") { AttendanceGroupsScreen(vm, nav) }
            composable("students") { StudentsScreen(vm, nav) }
            composable("subject/{id}", listOf(longArg("id"))) {
                SubjectScreen(vm, nav, it.arguments!!.getLong("id"), back)
            }
            composable("group/{id}", listOf(longArg("id"))) {
                GroupScreen(vm, nav, it.arguments!!.getLong("id"), back)
            }
            composable("student/{id}", listOf(longArg("id"))) {
                StudentScreen(vm, nav, it.arguments!!.getLong("id"), back)
            }
            composable("import/{id}", listOf(longArg("id"))) {
                ImportScreen(repo, it.arguments!!.getLong("id"), back)
            }
            composable(
                "take/{id}?day={day}",
                listOf(longArg("id"), navArgument("day") { type = NavType.LongType; defaultValue = Long.MIN_VALUE }),
            ) {
                val day = it.arguments!!.getLong("day")
                val date = if (day == Long.MIN_VALUE) LocalDate.now() else LocalDate.ofEpochDay(day)
                TakeAttendanceScreen(vm, it.arguments!!.getLong("id"), date, back)
            }
            composable("groupHistory/{id}", listOf(longArg("id"))) {
                GroupHistoryScreen(vm, nav, it.arguments!!.getLong("id"), back)
            }
            composable("history/{group}/{enrollment}", listOf(longArg("group"), longArg("enrollment"))) {
                StudentHistoryScreen(vm, it.arguments!!.getLong("group"), it.arguments!!.getLong("enrollment"), back)
            }
        }
    }
}
