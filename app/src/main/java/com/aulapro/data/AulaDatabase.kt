package com.aulapro.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

// Al cambiar el esquema: subir la versión y añadir una Migration.
// Nunca usar fallbackToDestructiveMigration(): borraría los datos del docente.
@Database(
    entities = [
        SubjectEntity::class, GroupEntity::class, StudentEntity::class, EnrollmentEntity::class,
        SessionEntity::class, RecordEntity::class, ChangeEntity::class,
        SlotEntity::class, CutEntity::class, EventEntity::class, TaskEntity::class,
        NoteEntity::class, DocumentEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AulaDatabase : RoomDatabase() {
    abstract fun dao(): AulaDao
    abstract fun planner(): PlannerDao

    companion object {
        fun create(context: Context): AulaDatabase =
            Room.databaseBuilder(context, AulaDatabase::class.java, "aulapro.db")
                .addMigrations(Migrations.FROM_1_TO_2)
                .build()
    }
}
