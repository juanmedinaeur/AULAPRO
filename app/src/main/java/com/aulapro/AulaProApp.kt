package com.aulapro

import android.app.Application
import com.aulapro.data.AulaDatabase
import com.aulapro.data.AulaRepository
import com.aulapro.data.DocumentStore
import com.aulapro.data.PlannerRepository
import com.aulapro.notifications.Reminders

/** Inyección de dependencias manual: suficiente y sin librerías extra. */
class AulaProApp : Application() {
    private val database by lazy { AulaDatabase.create(this) }
    val repository by lazy { AulaRepository(database) }
    val planner by lazy { PlannerRepository(database, DocumentStore(this)) }

    override fun onCreate() {
        super.onCreate()
        Reminders.schedule(this)
    }
}
