package com.example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.configureAppCheck
import com.example.ui.MedAsApp
import com.example.ui.theme.MedASTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashDiagnosticLogger()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        try {
            configureAppCheck(this, intent)
        } catch (t: Throwable) {
            Log.e(TAG, "App Check init failed safely during MainActivity.onCreate", t)
        }

        val app = application as? MedAsApplication
        val container = app?.container
        val startupError = app?.startupError ?: if (container == null) {
            "Application container could not be initialized."
        } else {
            null
        }

        setContent {
            if (container != null && startupError == null) {
                MedAsApp(container = container)
            } else {
                MedASTheme {
                    StartupFailureScreen(
                        errorDetails = startupError ?: "Unknown startup error."
                    )
                }
            }
        }
    }

    private fun installCrashDiagnosticLogger() {
        val existingHandler = Thread.getDefaultUncaughtExceptionHandler()
        if (existingHandler is MedAsDiagnosticExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(
            MedAsDiagnosticExceptionHandler(existingHandler)
        )
    }

    private class MedAsDiagnosticExceptionHandler(
        private val delegate: Thread.UncaughtExceptionHandler?
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            Log.e(
                "MedAsCrash",
                "Uncaught exception on thread '${thread.name}': ${throwable::class.java.name}: ${throwable.message}",
                throwable
            )
            delegate?.uncaughtException(thread, throwable)
        }
    }

    private companion object {
        const val TAG = "MainActivity"
    }
}

@Composable
private fun StartupFailureScreen(errorDetails: String) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Unable to start MED SIGN",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = errorDetails,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}
