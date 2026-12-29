package app.chompass.ui.home

import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import app.chompass.AppContainer
import app.chompass.ChompassApp
import app.chompass.data.FreshDataStoreRule
import java.time.LocalDate
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/**
 * Builds the real Home view model. Its init collectors start on the immediate
 * main dispatcher, so a property they use that is declared below init is still
 * null and crashes the app on every launch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class HomeViewModelStartTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    @Test
    fun `home starts on today without crashing`() {
        // Attached but not created: onCreate would start process-wide observers.
        val app = ChompassApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app,
            "attachBaseContext",
            ReflectionHelpers.ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication()),
        )
        val container = AppContainer(app)
        // Home opens with the settings already loaded, so init gets them without waiting.
        runBlocking { container.prefs.fastingSession.first() }
        // A coroutine failure kills the app through this handler; a test would ignore it.
        val thread = Thread.currentThread()
        val originalHandler = thread.uncaughtExceptionHandler
        var crash: Throwable? = null
        thread.setUncaughtExceptionHandler { _, e -> crash = crash ?: e }
        try {
            val vm = HomeViewModel(container)
            shadowOf(Looper.getMainLooper()).idle()
            vm.viewModelScope.cancel()
            crash?.let { throw AssertionError("Home crashed on start", it) }
            assertEquals(LocalDate.now(), vm.ui.value.date)
        } finally {
            thread.uncaughtExceptionHandler = originalHandler
        }
    }
}
