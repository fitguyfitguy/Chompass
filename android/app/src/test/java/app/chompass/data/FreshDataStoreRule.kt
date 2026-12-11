package app.chompass.data

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment

/**
 * Clears the process-wide Preferences DataStore before every test. Robolectric keeps
 * [ChompassDataStoreHolder] alive across tests of one sandbox, so rows written by an earlier
 * test or class would otherwise leak into this one.
 */
class FreshDataStoreRule : TestRule {
    override fun apply(base: Statement, description: Description): Statement =
        object : Statement() {
            override fun evaluate() {
                runBlocking { RuntimeEnvironment.getApplication().fudaiDataStore.edit { it.clear() } }
                base.evaluate()
            }
        }
}
