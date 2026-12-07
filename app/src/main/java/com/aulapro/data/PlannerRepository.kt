package com.aulapro.data

import androidx.room.withTransaction
import com.aulapro.domain.CutRules
import com.aulapro.domain.Schedule
import com.aulapro.domain.TimeSlot
import java.time.LocalDate

class PlannerRepository(private val db: AulaDatabase, val files: DocumentStore) {
    private val dao = db.planner()

    fun slots() = dao.slots()
    fun cuts() = dao.cuts()
    fun events() = dao.events()
    fun tasks() = dao.tasks()
    fun notes() = dao.notes()
    fun documents() = dao.documents()

    suspend fun saveSlot(slot: SlotEntity) {
        Schedule.error(TimeSlot(slot.dayOfWeek, slot.startMinute, slot.endMinute))?.let { throw IllegalArgumentException(it) }
        val clean = slot.copy(room = slot.room.trim())
        if (clean.id == 0L) dao.insertSlot(clean) else dao.updateSlot(clean)
    }

    suspend fun deleteSlot(id: Long) = dao.deleteSlot(id)

    suspend fun saveCut(cut: CutEntity): Unit = db.withTransaction {
        val others = dao.cutsOf(cut.subjectId).filter { it.id != cut.id }.map { it.weight }
        val start = cut.startDay?.let { LocalDate.ofEpochDay(it) }
        val end = cut.endDay?.let { LocalDate.ofEpochDay(it) }
        CutRules.error(cut.name, cut.weight, others, start, end)?.let { throw IllegalArgumentException(it) }
        val clean = cut.copy(name = cut.name.trim(), notes = cut.notes.trim())
        if (clean.id == 0L) dao.insertCut(clean) else dao.updateCut(clean)
    }

    /** Crea los cortes que faltan, sin porcentajes ni fechas inventadas. */
    suspend fun createCuts(subjectId: Long, count: Int): Unit = db.withTransaction {
        val existing = dao.cutsOf(subjectId)
        var position = existing.maxOfOrNull { it.position } ?: 0
        repeat((count - existing.size).coerceAtLeast(0)) {
            position++
            dao.insertCut(CutEntity(subjectId = subjectId, position = position, name = "Corte $position"))
        }
    }

    suspend fun deleteCut(id: Long) = dao.deleteCut(id)

    suspend fun saveEvent(event: EventEntity) {
        require(event.title.isNotBlank()) { "Escribe el título del evento" }
        val clean = event.copy(title = event.title.trim(), notes = event.notes.trim())
        if (clean.id == 0L) dao.insertEvent(clean) else dao.updateEvent(clean)
    }

    suspend fun deleteEvent(id: Long) = dao.deleteEvent(id)

    suspend fun saveTask(task: TaskEntity) {
        require(task.title.isNotBlank()) { "Escribe el título de la tarea" }
        val clean = task.copy(title = task.title.trim(), description = task.description.trim())
        if (clean.id == 0L) dao.insertTask(clean) else dao.updateTask(clean)
    }

    suspend fun deleteTask(id: Long) = dao.deleteTask(id)

    suspend fun saveNote(note: NoteEntity) {
        require(note.title.isNotBlank() || note.body.isNotBlank()) { "El apunte está vacío" }
        val clean = note.copy(
            title = note.title.trim().ifEmpty { note.body.trim().lineSequence().first().take(40) },
            updatedAt = System.currentTimeMillis(),
        )
        if (clean.id == 0L) dao.insertNote(clean) else dao.updateNote(clean)
    }

    suspend fun deleteNote(id: Long) = dao.deleteNote(id)

    /** Si falla el registro en la base de datos, no queda un archivo huérfano. */
    suspend fun addDocument(document: DocumentEntity) {
        try {
            dao.insertDocument(document)
        } catch (e: Exception) {
            files.delete(document.storedName)
            throw e
        }
    }

    suspend fun deleteDocument(document: DocumentEntity) {
        dao.deleteDocument(document.id)
        files.delete(document.storedName)
    }
}
