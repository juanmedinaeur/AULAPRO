package com.aulapro

import android.app.Application
import com.aulapro.data.AulaDatabase
import com.aulapro.data.AulaRepository

/** Inyección de dependencias manual: suficiente y sin librerías extra. */
class AulaProApp : Application() {
    val repository by lazy { AulaRepository(AulaDatabase.create(this)) }
}
