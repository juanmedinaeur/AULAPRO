package com.aulapro.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "schedule_slots",
    foreignKeys = [ForeignKey(entity = GroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("groupId")],
)
data class SlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val dayOfWeek: Int,
    val startMinute: Int,
    val endMinute: Int,
    val room: String = "",
)

@Entity(
    tableName = "cuts",
    foreignKeys = [ForeignKey(entity = SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("subjectId")],
)
data class CutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: Long,
    val position: Int,
    val name: String,
    val startDay: Long? = null,
    val endDay: Long? = null,
    val weight: Double = 0.0,
    val notes: String = "",
)

// Eventos, tareas, apuntes y documentos usan SET_NULL: borrar una asignatura
// no elimina el trabajo del docente, solo lo deja como "general".
@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(entity = SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = GroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = CutEntity::class, parentColumns = ["id"], childColumns = ["cutId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("subjectId"), Index("groupId"), Index("cutId")],
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val type: String,
    val epochDay: Long,
    val minute: Int? = null,
    val notes: String = "",
    val subjectId: Long? = null,
    val groupId: Long? = null,
    val cutId: Long? = null,
    val remind: Boolean = true,
)

@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(entity = SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = GroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("subjectId"), Index("groupId")],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val subjectId: Long? = null,
    val groupId: Long? = null,
    val dueDay: Long? = null,
    val priority: Int = 1,
    val done: Boolean = false,
)

@Entity(
    tableName = "notes",
    foreignKeys = [ForeignKey(entity = SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("subjectId")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String = "",
    val subjectId: Long? = null,
    val updatedAt: Long = 0,
)

@Entity(
    tableName = "documents",
    foreignKeys = [
        ForeignKey(entity = SubjectEntity::class, parentColumns = ["id"], childColumns = ["subjectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = GroupEntity::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = CutEntity::class, parentColumns = ["id"], childColumns = ["cutId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("subjectId"), Index("groupId"), Index("cutId")],
)
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mime: String,
    val storedName: String,
    val size: Long,
    val category: String,
    val subjectId: Long? = null,
    val groupId: Long? = null,
    val cutId: Long? = null,
    val addedAt: Long = 0,
)

@Dao
interface PlannerDao {
    @Query("SELECT * FROM schedule_slots ORDER BY dayOfWeek, startMinute")
    fun slots(): Flow<List<SlotEntity>>
    @Insert suspend fun insertSlot(slot: SlotEntity)
    @Update suspend fun updateSlot(slot: SlotEntity)
    @Query("DELETE FROM schedule_slots WHERE id = :id") suspend fun deleteSlot(id: Long)

    @Query("SELECT * FROM cuts ORDER BY subjectId, position, id")
    fun cuts(): Flow<List<CutEntity>>
    @Query("SELECT * FROM cuts WHERE subjectId = :subjectId ORDER BY position, id")
    suspend fun cutsOf(subjectId: Long): List<CutEntity>
    @Insert suspend fun insertCut(cut: CutEntity)
    @Update suspend fun updateCut(cut: CutEntity)
    @Query("DELETE FROM cuts WHERE id = :id") suspend fun deleteCut(id: Long)

    @Query("SELECT * FROM events ORDER BY epochDay, minute")
    fun events(): Flow<List<EventEntity>>
    @Insert suspend fun insertEvent(event: EventEntity)
    @Update suspend fun updateEvent(event: EventEntity)
    @Query("DELETE FROM events WHERE id = :id") suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM tasks ORDER BY done, dueDay IS NULL, dueDay, priority DESC, id")
    fun tasks(): Flow<List<TaskEntity>>
    @Insert suspend fun insertTask(task: TaskEntity)
    @Update suspend fun updateTask(task: TaskEntity)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun deleteTask(id: Long)

    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun notes(): Flow<List<NoteEntity>>
    @Insert suspend fun insertNote(note: NoteEntity)
    @Update suspend fun updateNote(note: NoteEntity)
    @Query("DELETE FROM notes WHERE id = :id") suspend fun deleteNote(id: Long)

    @Query("SELECT * FROM documents ORDER BY addedAt DESC")
    fun documents(): Flow<List<DocumentEntity>>
    @Insert suspend fun insertDocument(document: DocumentEntity)
    @Query("DELETE FROM documents WHERE id = :id") suspend fun deleteDocument(id: Long)
}
