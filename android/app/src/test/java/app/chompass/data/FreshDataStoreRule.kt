package app.chompass.data

import android.os.Looper
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * Clears the process-wide Preferences DataStore before every test. Robolectric keeps
 * [ChompassDataStoreHolder] alive across tests of one sandbox, so rows written by an earlier
 * test or class would otherwise leak into this one.
 */
class FreshDataStoreRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement =
        object : Statement() {
            override fun evaluate() {
                clearStore()
                try {
                    base.evaluate()
                } finally {
                    // A store write this test left in flight resumes on the main looper.
                    // Robolectric drops the looper's messages between tests, which would
                    // block the store for every later test, so let it finish now.
                    clearStore()
                }
            }
        }

    /** Clears the store while the main looper keeps running. */
    private fun clearStore() {
        val app = RuntimeEnvironment.getApplication()
        val clear = CoroutineScope(Dispatchers.IO).async { app.fudaiDataStore.edit { it.clear() } }
        val end = System.nanoTime() + 30_000_000_000
        while (!clear.isCompleted) {
            check(System.nanoTime() < end) { "The Preferences DataStore is blocked" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        runBlocking { clear.await() }
    }
}
