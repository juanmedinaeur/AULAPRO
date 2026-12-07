package com.aulapro.data

import androidx.room.withTransaction
import com.aulapro.domain.AttendanceStatus
import com.aulapro.domain.ImportAction
import com.aulapro.domain.ImportRow
import com.aulapro.domain.StudentRules

data class ImportResult(val created: Int, val enrolled: Int, val updated: Int, val skipped: Int)

class AulaRepository(private val db: AulaDatabase) {
    private val dao = db.dao()

    fun subjects() = dao.subjects()
    fun groups() = dao.groups()
    fun students() = dao.students()
    fun enrolled(groupId: Long) = dao.enrolled(groupId)
    fun enrollmentsOf(studentId: Long) = dao.enrollmentsOf(studentId)
    fun sessions(groupId: Long) = dao.sessions(groupId)
    fun groupsWithSessionOn(epochDay: Long) = dao.groupsWithSessionOn(epochDay)
    fun groupAttendance(groupId: Long) = dao.groupAttendance(groupId)
    fun changes(enrollmentId: Long) = dao.changes(enrollmentId)

    suspend fun saveSubject(subject: SubjectEntity) {
        require(subject.name.isNotBlank()) { "El nombre es obligatorio" }
        require(subject.period.isNotBlank()) { "El periodo académico es obligatorio" }
        require(subject.cutCount in 1..10) { "El número de cortes debe estar entre 1 y 10" }
        if (subject.id == 0L) dao.insertSubject(subject) else dao.updateSubject(subject)
    }

    suspend fun deleteSubject(id: Long) = dao.deleteSubject(id)

    suspend fun saveGroup(group: GroupEntity) {
        require(group.name.isNotBlank()) { "El nombre del grupo es obligatorio" }
        val clean = group.copy(name = group.name.trim())
        if (clean.id == 0L) dao.insertGroup(clean) else dao.updateGroup(clean)
    }

    suspend fun deleteGroup(id: Long) = dao.deleteGroup(id)

    suspend fun student(id: Long) = dao.student(id)

    suspend fun updateStudent(student: StudentEntity) {
        val clean = clean(student)
        val clash = dao.studentsNow().any { it.id != clean.id && clean.institutionalId != null && it.institutionalId == clean.institutionalId }
        require(!clash) { "Ya existe otro estudiante con ese ID" }
        dao.updateStudent(clean)
    }

    /** Si el ID ya existe, matricula a la persona existente en vez de duplicarla. */
    suspend fun addStudent(student: StudentEntity, groupId: Long): Unit = db.withTransaction {
        val clean = clean(student)
        val existing = clean.institutionalId?.let { id -> dao.studentsNow().firstOrNull { it.institutionalId == id } }
        if (existing != null) {
            require(StudentRules.sameName(existing.fullName, clean.fullName)) {
                "Ese ID ya pertenece a ${existing.fullName}. Revisa el ID."
            }
        }
        enroll(existing?.id ?: dao.insertStudent(clean), groupId)
    }

    suspend fun enrollExisting(studentId: Long, groupId: Long): Unit = db.withTransaction {
        enroll(studentId, groupId)
        Unit
    }

    /** Solo se puede borrar a quien no está matriculado: así no se pierde historial. */
    suspend fun deleteStudent(student: StudentEntity): Unit = db.withTransaction {
        require(dao.enrollmentCount(student.id) == 0) {
            "No se puede eliminar: tiene matrículas con historial. Retíralo del grupo en su lugar."
        }
        dao.deleteStudent(student)
    }

    suspend fun setEnrollmentActive(enrollmentId: Long, active: Boolean) =
        dao.setEnrollmentActive(enrollmentId, active)

    suspend fun studentsNow() = dao.studentsNow()

    /** Devuelve true si creó o reactivó la matrícula. */
    private suspend fun enroll(studentId: Long, groupId: Long): Boolean {
        val current = dao.enrollment(studentId, groupId)
        return when {
            current == null -> { dao.insertEnrollment(EnrollmentEntity(studentId = studentId, groupId = groupId)); true }
            !current.active -> { dao.setEnrollmentActive(current.id, true); true }
            else -> false
        }
    }

    /** Importación atómica: o entra todo lo confirmado o no entra nada. Nunca borra. */
    suspend fun applyImport(groupId: Long, rows: List<ImportRow>, updateContacts: Boolean): ImportResult =
        db.withTransaction {
            var created = 0
            var enrolled = 0
            var updated = 0
            var skipped = 0
            for (row in rows) {
                when (row.action) {
                    ImportAction.SKIP -> skipped++
                    ImportAction.CREATE -> {
                        val id = dao.insertStudent(
                            clean(StudentEntity(fullName = row.data.fullName, institutionalId = row.data.institutionalId, email = row.data.email, phone = row.data.phone)),
                        )
                        created++
                        if (enroll(id, groupId)) enrolled++
                    }
                    ImportAction.USE_EXISTING -> {
                        val old = requireNotNull(row.matchedId?.let { dao.student(it) }) { "El estudiante de la fila ${row.line} ya no existe" }
                        val new = old.copy(
                            institutionalId = old.institutionalId ?: row.data.institutionalId,
                            email = if (row.data.email.isNotBlank() && (old.email.isBlank() || updateContacts)) row.data.email else old.email,
                            phone = if (row.data.phone.isNotBlank() && (old.phone.isBlank() || updateContacts)) row.data.phone else old.phone,
                        )
                        if (new != old) { dao.updateStudent(new); updated++ }
                        if (enroll(old.id, groupId)) enrolled++
                    }
                }
            }
            ImportResult(created, enrolled, updated, skipped)
        }

    suspend fun loadSession(groupId: Long, epochDay: Long): Pair<SessionEntity?, List<RecordEntity>> {
        val session = dao.session(groupId, epochDay)
        return session to (session?.let { dao.records(it.id) } ?: emptyList())
    }

    suspend fun saveAttendance(groupId: Long, epochDay: Long, marks: Map<Long, AttendanceStatus>): Unit =
        db.withTransaction {
            require(marks.isNotEmpty()) { "No hay estudiantes para registrar" }
            val now = System.currentTimeMillis()
            val sessionId = dao.session(groupId, epochDay)?.id
                ?: dao.insertSession(SessionEntity(groupId = groupId, epochDay = epochDay, createdAt = now))
            val existing = dao.records(sessionId).associateBy { it.enrollmentId }
            for ((enrollmentId, status) in marks) {
                val old = existing[enrollmentId]
                if (old == null) {
                    dao.insertRecord(RecordEntity(sessionId = sessionId, enrollmentId = enrollmentId, status = status.name))
                } else if (old.status != status.name) {
                    dao.updateRecord(old.copy(status = status.name))
                    dao.insertChange(ChangeEntity(recordId = old.id, oldStatus = old.status, newStatus = status.name, changedAt = now))
                }
            }
        }

    suspend fun correctRecord(recordId: Long, status: AttendanceStatus, reason: String): Unit =
        db.withTransaction {
            val old = requireNotNull(dao.record(recordId)) { "El registro ya no existe" }
            if (old.status != status.name) {
                dao.updateRecord(old.copy(status = status.name))
                dao.insertChange(
                    ChangeEntity(recordId = old.id, oldStatus = old.status, newStatus = status.name, changedAt = System.currentTimeMillis(), reason = reason.trim()),
                )
            }
        }

    suspend fun deleteSession(id: Long) = dao.deleteSession(id)

    private fun clean(s: StudentEntity): StudentEntity {
        require(s.fullName.isNotBlank()) { "El nombre es obligatorio" }
        require(s.email.isBlank() || StudentRules.isValidEmail(s.email.trim())) { "El correo no es válido" }
        return s.copy(
            fullName = StudentRules.cleanName(s.fullName),
            institutionalId = StudentRules.normalizeId(s.institutionalId),
            email = s.email.trim(),
            phone = s.phone.trim(),
        )
    }
}
