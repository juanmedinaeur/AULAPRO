package com.aulapro.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "subjects")
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val code: String = "",
    val period: String,
    val description: String = "",
    val cutCount: Int = 3,
)

@Entity(
    tableName = "course_groups",
    foreignKeys = [ForeignKey(entity = SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["subjectId", "name"], unique = true)],
)
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val name: String,
)

/** Registro único de la persona. institutionalId es null (no "") cuando no se conoce. */
@Entity(tableName = "students", indices = [Index(value = ["institutionalId"], unique = true)])
data class StudentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val institutionalId: String? = null,
    val email: String = "",
    val phone: String = "",
)

/** Matrícula: de ella cuelga la asistencia, así cada curso es independiente. */
@Entity(
    tableName = "enrollments",
    foreignKeys = [
        ForeignKey(entity = StudentEntity::class, parentColumns = ["id"], childColumns = ["studentId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = GroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["studentId", "groupId"], unique = true), Index("groupId")],
)
data class EnrollmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val studentId: Long,
    val groupId: Long,
    @ColumnInfo(defaultValue = "1") val active: Boolean = true,
)

@Entity(
    tableName = "class_sessions",
    foreignKeys = [ForeignKey(entity = GroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["groupId", "epochDay"], unique = true)],
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val epochDay: Long,
    val createdAt: Long,
)

@Entity(
    tableName = "attendance_records",
    foreignKeys = [
        ForeignKey(entity = SessionEntity::class, parentColumns = ["id"], childColumns = ["sessionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = EnrollmentEntity::class, parentColumns = ["id"], childColumns = ["enrollmentId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["sessionId", "enrollmentId"], unique = true), Index("enrollmentId")],
)
data class RecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val enrollmentId: Long,
    val status: String,
)

@Entity(
    tableName = "attendance_changes",
    foreignKeys = [ForeignKey(entity = RecordEntity::class, parentColumns = ["id"], childColumns = ["recordId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("recordId")],
)
data class ChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: Long,
    val oldStatus: String,
    val newStatus: String,
    val changedAt: Long,
    val reason: String = "",
)
