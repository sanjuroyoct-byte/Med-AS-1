package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.configureAppCheck
import com.example.data.firebase.resolveWebClientId
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = MedAsApplication::class)
class AppStartupCrashAuditTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `application and main activity launch cleanly without startup exceptions`() {
        val app = ApplicationProvider.getApplicationContext<Context>() as MedAsApplication
        assertNotNull("AppContainer must initialize in MedAsApplication", app.container)
        assertNull("Startup error should be null", app.startupError)

        composeRule.waitForIdle()
        assertFalse("MainActivity must not finish immediately on launch", composeRule.activity.isFinishing)
    }

    @Test
    fun `default_web_client_id resolves to real OAuth client and not placeholder`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val clientId = resolveWebClientId(context)
        assertNotNull("default_web_client_id must resolve from google-services.json", clientId)
        assertNotEquals("placeholder", clientId)
        assertTrue(
            "Expected Google OAuth web client ID ending in .apps.googleusercontent.com",
            clientId!!.endsWith(".apps.googleusercontent.com")
        )
    }

    @Test
    fun `configureAppCheck persists explicit debug token synchronously and survives missing extra`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        configureAppCheck(context, Intent())
        assertTrue(FirebaseApp.getApps(context).isNotEmpty())

        val token = "11111111-2222-3333-4444-555555555555"
        val intent = Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", token)
        configureAppCheck(context, intent)

        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val debugPrefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        assertEquals(token, debugPrefs.getString("com.google.firebase.appcheck.debug.DEBUG_SECRET", null))
    }

    @Test
    fun `bundled TM question banks, instant notes, and viva stations import without crashing`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>() as MedAsApplication
        val container = app.container!!
        container.syllabusRepository.ensureOfficialTmBanksImported()
        val questions = container.database.medAsDao().getAllQuestionsSync()
        assertTrue("Bundled TM question banks should populate questions", questions.isNotEmpty())
        val stations = container.database.medAsDao().countPracticalVivaStationsSync()
        assertTrue("Bundled practical/viva stations should seed", stations > 0)
    }
}
