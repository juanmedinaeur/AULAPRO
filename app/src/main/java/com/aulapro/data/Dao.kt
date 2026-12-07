package com.aulapro.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class SubjectSummary(
    val id: Long, val name: String, val code: String, val period: String,
    val description: String, val cutCount: Int, val groupCount: Int, val studentCount: Int,
)

data class GroupInfo(
    val id: Long, val subjectId: Long, val name: String, val subjectName: String,
    val period: String, val studentCount: Int,
)

data class EnrolledStudent(
    val enrollmentId: Long, val studentId: Long, val groupId: Long, val active: Boolean,
    val fullName: String, val institutionalId: String?, val email: String, val phone: String,
)

data class StudentEnrollment(
    val enrollmentId: Long, val groupId: Long, val groupName: String,
    val subjectName: String, val period: String, val active: Boolean,
)

data class AttendanceRow(
    val recordId: Long, val sessionId: Long, val enrollmentId: Long,
    val epochDay: Long, val status: String,
)

data class ChangeRow(
    val id: Long, val recordId: Long, val epochDay: Long, val oldStatus: String,
    val newStatus: String, val changedAt: Long, val reason: String,
)

@Dao
interface AulaDao {
    // Asignaturas
    @Query(
        """SELECT s.id, s.name, s.code, s.period, s.description, s.cutCount,
        (SELECT COUNT(*) FROM course_groups g WHERE g.subjectId = s.id) AS groupCount,
        (SELECT COUNT(DISTINCT e.studentId) FROM enrollments e JOIN course_groups g ON g.id = e.groupId
            WHERE g.subjectId = s.id AND e.active = 1) AS studentCount
        FROM subjects s ORDER BY s.period DESC, s.name COLLATE NOCASE""",
    )
    fun subjects(): Flow<List<SubjectSummary>>

    @Insert suspend fun insertSubject(subject: SubjectEntity): Long
    @Update suspend fun updateSubject(subject: SubjectEntity)
    @Query("DELETE FROM subjects WHERE id = :id") suspend fun deleteSubject(id: Long)

    // Grupos
    @Query(
        """SELECT g.id, g.subjectId, g.name, s.name AS subjectName, s.period,
        (SELECT COUNT(*) FROM enrollments e WHERE e.groupId = g.id AND e.active = 1) AS studentCount
        FROM course_groups g JOIN subjects s ON s.id = g.subjectId
        ORDER BY s.period DESC, s.name COLLATE NOCASE, g.name COLLATE NOCASE""",
    )
    fun groups(): Flow<List<GroupInfo>>

    @Insert suspend fun insertGroup(group: GroupEntity): Long
    @Update suspend fun updateGroup(group: GroupEntity)
    @Query("DELETE FROM course_groups WHERE id = :id") suspend fun deleteGroup(id: Long)

    // Estudiantes
    @Query("SELECT * FROM students ORDER BY fullName COLLATE NOCASE")
    fun students(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students")
    suspend fun studentsNow(): List<StudentEntity>

    @Query("SELECT * FROM students WHERE id = :id")
    suspend fun student(id: Long): StudentEntity?

    @Insert suspend fun insertStudent(student: StudentEntity): Long
    @Update suspend fun updateStudent(student: StudentEntity)
    @Delete suspend fun deleteStudent(student: StudentEntity)

    // Matrículas
    @Query(
        """SELECT e.id AS enrollmentId, st.id AS studentId, e.groupId, e.active,
        st.fullName, st.institutionalId, st.email, st.phone
        FROM enrollments e JOIN students st ON st.id = e.studentId
        WHERE e.groupId = :groupId ORDER BY st.fullName COLLATE NOCASE""",
    )
    fun enrolled(groupId: Long): Flow<List<EnrolledStudent>>

    @Query(
        """SELECT e.id AS enrollmentId, e.groupId, g.name AS groupName, s.name AS subjectName, s.period, e.active
        FROM enrollments e JOIN course_groups g ON g.id = e.groupId JOIN subjects s ON s.id = g.subjectId
        WHERE e.studentId = :studentId ORDER BY s.period DESC, s.name""",
    )
    fun enrollmentsOf(studentId: Long): Flow<List<StudentEnrollment>>

    @Query("SELECT * FROM enrollments WHERE studentId = :studentId AND groupId = :groupId")
    suspend fun enrollment(studentId: Long, groupId: Long): EnrollmentEntity?

    @Query("SELECT COUNT(*) FROM enrollments WHERE studentId = :studentId")
    suspend fun enrollmentCount(studentId: Long): Int

    @Insert suspend fun insertEnrollment(enrollment: EnrollmentEntity): Long

    @Query("UPDATE enrollments SET active = :active WHERE id = :id")
    suspend fun setEnrollmentActive(id: Long, active: Boolean)

    // Asistencia
    @Query("SELECT * FROM class_sessions WHERE groupId = :groupId AND epochDay = :epochDay")
    suspend fun session(groupId: Long, epochDay: Long): SessionEntity?

    @Insert suspend fun insertSession(session: SessionEntity): Long
    @Query("DELETE FROM class_sessions WHERE id = :id") suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM class_sessions WHERE groupId = :groupId ORDER BY epochDay DESC")
    fun sessions(groupId: Long): Flow<List<SessionEntity>>

    @Query("SELECT groupId FROM class_sessions WHERE epochDay = :epochDay")
    fun groupsWithSessionOn(epochDay: Long): Flow<List<Long>>

    @Query("SELECT * FROM attendance_records WHERE sessionId = :sessionId")
    suspend fun records(sessionId: Long): List<RecordEntity>

    @Query("SELECT * FROM attendance_records WHERE id = :id")
    suspend fun record(id: Long): RecordEntity?

    @Insert suspend fun insertRecord(record: RecordEntity): Long
    @Update suspend fun updateRecord(record: RecordEntity)
    @Insert suspend fun insertChange(change: ChangeEntity)

    @Query(
        """SELECT r.id AS recordId, r.sessionId, r.enrollmentId, c.epochDay, r.status
        FROM attendance_records r JOIN class_sessions c ON c.id = r.sessionId
        WHERE c.groupId = :groupId ORDER BY c.epochDay DESC""",
    )
    fun groupAttendance(groupId: Long): Flow<List<AttendanceRow>>

    @Query(
        """SELECT h.id, h.recordId, c.epochDay, h.oldStatus, h.newStatus, h.changedAt, h.reason
        FROM attendance_changes h
        JOIN attendance_records r ON r.id = h.recordId
        JOIN class_sessions c ON c.id = r.sessionId
        WHERE r.enrollmentId = :enrollmentId ORDER BY h.changedAt DESC""",
    )
    fun changes(enrollmentId: Long): Flow<List<ChangeRow>>
}
