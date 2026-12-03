package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.data.ai.configureAppCheck
import com.example.ui.MedAsApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        try {
            configureAppCheck(this, intent)
        } catch (e: Exception) {
            Log.e("MainActivity", "App Check init failed", e)
        }

        val app = application as? MedAsApplication
        val container = app?.container

        setContent {
            if (container != null) {
                MedAsApp(container = container)
            }
        }
    }
}
