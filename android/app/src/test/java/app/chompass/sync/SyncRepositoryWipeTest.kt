package app.chompass.sync

import app.chompass.data.PreferencesStore
import app.chompass.data.SyncRevision
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Regression for the revision cache vs delete-all-data: a touch schedules a
 * debounced flush of the in-memory map. The wipe used to write tombstones
 * straight to prefs, so that pending flush (and any later touch) wrote the
 * pre-wipe live map back over them and a later sync resurrected wiped rows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class SyncRepositoryWipeTest {
    private lateinit var prefs: PreferencesStore
    private lateinit var repo: SyncRepository

    @Before
    fun setUp() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        prefs = PreferencesStore(app)
        // Revision tracking only runs when a WebDAV URL is set.
        prefs.setWebDavUrl("https://dav.example/chompass.json")
        repo = SyncRepository(
            prefs = prefs,
            appContext = app,
            keyStoreProvider = { throw AssertionError("KeyStore must not be resolved here") },
        )
    }

    @Test
    fun `wipe tombstones survive the pending flush and later touches`() = runBlocking {
        val wipedId = UUID.randomUUID()
        repo.touch(wipedId, "food")

        val tombstones = mapOf(
            wipedId.toString() to SyncRevision(
                updatedAt = "2026-12-11T10:00:00Z",
                deletedAt = "2026-12-11T10:00:00Z",
                kind = "food",
            ),
        )
        repo.applyWipeTombstones(tombstones)

        // Past the 250 ms debounce: the cancelled flush must not fire.
        Thread.sleep(400)
        assertEquals(tombstones, prefs.syncRevisions.first())
        assertEquals(tombstones, repo.currentRevisions())

        // A later touch builds on the tombstone map, never the pre-wipe one.
        val newId = UUID.randomUUID()
        repo.touch(newId, "food")
        repo.flushRevisions()

        val stored = prefs.syncRevisions.first()
        assertNotNull(stored[wipedId.toString()]?.deletedAt)
        assertNull(stored[newId.toString()]?.deletedAt)
        assertEquals(2, stored.size)
    }

    @Test
    fun `a single tombstone reaches prefs without waiting for the debounce`() = runBlocking {
        val id = UUID.randomUUID()
        repo.touch(id, "food")
        repo.tombstone(id, "food")
        // No flush call and no sleep: tombstone() flushes before returning,
        // so a kill right after a delete cannot lose it.
        val stored = prefs.syncRevisions.first()
        assertNotNull(stored[id.toString()]?.deletedAt)
    }
}
