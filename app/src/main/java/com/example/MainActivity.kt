package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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

        val container = (application as? MedAsApplication)?.container

        setContent {
            var crashText by remember {
                mutableStateOf(
                    if (container == null) "Failed to initialize app container." else null
                )
            }

            val currentCrash = crashText
            if (currentCrash != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = currentCrash)
                }
            } else if (container != null) {
                try {
                    MedAsApp(container = container)
                } catch (e: Exception) {
                    Log.e("MainActivity", "MedAsApp failed", e)
                    crashText = "${e::class.simpleName}: ${e.message}"
                }
            }
        }
    }
}
