package com.aulapro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aulapro.ui.AulaProRoot
import com.aulapro.ui.AulaProTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AulaProApp
        setContent { AulaProTheme { AulaProRoot(app.repository, app.planner) } }
    }
}
