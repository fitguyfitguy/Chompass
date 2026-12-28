package app.chompass.data

import app.chompass.services.health.ExternalBodyComposition
import app.chompass.services.health.HealthConnectManager
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A deleted scale reading must not come back with the next Health Connect import. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BodyCompositionHcTombstoneTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()

    @Test
    fun deletedReadingStaysDeletedOnReimport() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val prefs = PreferencesStore(app)
        val repo = BodyCompositionRepository(prefs, ProfileRepository(prefs), HealthConnectManager(app))
        val now = Instant.parse("2026-08-10T12:00:00Z")
        val deleted = ExternalBodyComposition(time = now, boneMassKg = 3.1, recordId = "bc-1")
        val kept = ExternalBodyComposition(time = now.minusSeconds(86_400), boneMassKg = 3.2, recordId = "bc-2")
        repo.importExternal(listOf(deleted, kept))
        repo.deleteEntry(prefs.bodyCompositions.first().single { it.boneMassKg == 3.1 }.id)

        repo.importExternal(listOf(deleted, kept))

        assertEquals(listOf(3.2), prefs.bodyCompositions.first().map { it.boneMassKg })
    }
}
