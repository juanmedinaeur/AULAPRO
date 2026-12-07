package com.aulapro.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Versión 1 -> 2: solo crea tablas nuevas. No modifica ni borra datos existentes. */
object Migrations {
    private val statements_1_2: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `schedule_slots` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `groupId` INTEGER NOT NULL, `dayOfWeek` INTEGER NOT NULL, `startMinute` INTEGER NOT NULL, `endMinute` INTEGER NOT NULL, `room` TEXT NOT NULL, FOREIGN KEY(`groupId`) REFERENCES `course_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_schedule_slots_groupId` ON `schedule_slots` (`groupId`)",
        "CREATE TABLE IF NOT EXISTS `cuts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `subjectId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `name` TEXT NOT NULL, `startDay` INTEGER, `endDay` INTEGER, `weight` REAL NOT NULL, `notes` TEXT NOT NULL, FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_cuts_subjectId` ON `cuts` (`subjectId`)",
        "CREATE TABLE IF NOT EXISTS `events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `type` TEXT NOT NULL, `epochDay` INTEGER NOT NULL, `minute` INTEGER, `notes` TEXT NOT NULL, `subjectId` INTEGER, `groupId` INTEGER, `cutId` INTEGER, `remind` INTEGER NOT NULL, FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`groupId`) REFERENCES `course_groups`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`cutId`) REFERENCES `cuts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_events_subjectId` ON `events` (`subjectId`)",
        "CREATE INDEX IF NOT EXISTS `index_events_groupId` ON `events` (`groupId`)",
        "CREATE INDEX IF NOT EXISTS `index_events_cutId` ON `events` (`cutId`)",
        "CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `subjectId` INTEGER, `groupId` INTEGER, `dueDay` INTEGER, `priority` INTEGER NOT NULL, `done` INTEGER NOT NULL, FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`groupId`) REFERENCES `course_groups`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_tasks_subjectId` ON `tasks` (`subjectId`)",
        "CREATE INDEX IF NOT EXISTS `index_tasks_groupId` ON `tasks` (`groupId`)",
        "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `subjectId` INTEGER, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_notes_subjectId` ON `notes` (`subjectId`)",
        "CREATE TABLE IF NOT EXISTS `documents` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `mime` TEXT NOT NULL, `storedName` TEXT NOT NULL, `size` INTEGER NOT NULL, `category` TEXT NOT NULL, `subjectId` INTEGER, `groupId` INTEGER, `cutId` INTEGER, `addedAt` INTEGER NOT NULL, FOREIGN KEY(`subjectId`) REFERENCES `subjects`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`groupId`) REFERENCES `course_groups`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`cutId`) REFERENCES `cuts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_documents_subjectId` ON `documents` (`subjectId`)",
        "CREATE INDEX IF NOT EXISTS `index_documents_groupId` ON `documents` (`groupId`)",
        "CREATE INDEX IF NOT EXISTS `index_documents_cutId` ON `documents` (`cutId`)",
    )

    val FROM_1_TO_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            statements_1_2.forEach { db.execSQL(it) }
        }
    }
}
