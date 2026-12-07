package com.aulapro.ui

import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aulapro.data.AulaRepository
import com.aulapro.domain.AttendanceEntry
import com.aulapro.domain.AttendanceStatus
import com.aulapro.domain.StudentData
import com.aulapro.files.StudentAttendance
import com.aulapro.data.AttendanceRow
import com.aulapro.data.EnrolledStudent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

abstract class BaseViewModel : ViewModel() {
    val message = MutableStateFlow<String?>(null)

    fun launchSafe(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                if (success != null) message.value = success
            } catch (e: CancellationException) {
                throw e
            } catch (e: SQLiteConstraintException) {
                message.value = "No se guardó: ya existe un registro con esos datos."
            } catch (e: Exception) {
                message.value = e.message ?: "Ocurrió un error inesperado"
            }
        }
    }
}

class MainViewModel(val repo: AulaRepository) : BaseViewModel() {
    val subjects = repo.subjects().state(emptyList())
    val groups = repo.groups().state(emptyList())
    val students = repo.students().state(emptyList())
    val groupsWithClassToday = repo.groupsWithSessionOn(LocalDate.now().toEpochDay()).state(emptyList())

    /** Contenido pendiente de escribir; vive aquí para sobrevivir a un giro de pantalla. */
    var pendingExport: ByteArray? = null

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
}

fun AttendanceRow.toEntry() =
    AttendanceEntry(LocalDate.ofEpochDay(epochDay), AttendanceStatus.valueOf(status))

fun EnrolledStudent.toData() = StudentData(fullName, institutionalId, email, phone)

/** Incluye a los retirados solo si tienen historial. */
fun attendanceByStudent(students: List<EnrolledStudent>, rows: List<AttendanceRow>): List<Pair<EnrolledStudent, StudentAttendance>> {
    val byEnrollment = rows.groupBy { it.enrollmentId }
    return students
        .filter { it.active || byEnrollment.containsKey(it.enrollmentId) }
        .map { s -> s to StudentAttendance(s.toData(), byEnrollment[s.enrollmentId].orEmpty().map { it.toEntry() }) }
}
