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
    ],
    version = 1,
    exportSchema = true,
)
abstract class AulaDatabase : RoomDatabase() {
    abstract fun dao(): AulaDao

    companion object {
        fun create(context: Context): AulaDatabase =
            Room.databaseBuilder(context, AulaDatabase::class.java, "aulapro.db").build()
    }
}
