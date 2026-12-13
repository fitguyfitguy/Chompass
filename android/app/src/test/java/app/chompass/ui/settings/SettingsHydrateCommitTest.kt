package app.chompass.ui.settings

import androidx.datastore.preferences.core.emptyPreferences
import app.chompass.data.toTrackerPrefs
import app.chompass.models.AIProvider
import app.chompass.models.AiProfile
import app.chompass.models.UserProfile
import java.time.Instant
import java.util.UUID
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHydrateCommitTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun writeGenUnchanged_takesIncomingWholesale() {
        val current = SettingsUiState(waterCupSizeMl = 300)
        val incoming = SettingsUiState(waterCupSizeMl = 400)
        val result = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 0)
        assertEquals(400, result.waterCupSizeMl)
    }

    @Test
    fun writeGenBumped_keepsCurrentCupAndMergesHealth() {
        val current = SettingsUiState(waterCupSizeMl = 500, healthConnectEnabled = false)
        val incoming = SettingsUiState(waterCupSizeMl = 300, healthConnectEnabled = true)
        val result = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 1)
        assertEquals(500, result.waterCupSizeMl)
        assertTrue(result.healthConnectEnabled)
    }

    /**
     * Device pass 2026-10-12: on a cold start the slow hydrate (Health Connect,
     * KeyStore, weather) landed after the user had added a profile and picked
     * Custom, repainting the section with the pre-action profile while the store
     * already had the new one active. The AI profile slice must never come from
     * the hydration snapshot.
     */
    @Test
    fun hydrateNeverRepaintsTheAiProfileSlice() {
        val gemini = AiProfile(
            id = UUID.randomUUID(),
            name = "Google Gemini",
            provider = AIProvider.GEMINI,
            model = "gemini-3.5-flash-lite",
            createdAt = Instant.ofEpochMilli(1_700_000_000_000),
        )
        val custom = AiProfile(
            id = UUID.randomUUID(),
            name = "flow-custom",
            provider = AIProvider.CUSTOM_OPENAI,
            model = "",
            createdAt = Instant.ofEpochMilli(1_700_000_100_000),
        )
        // Live state right after the add-profile + provider-pick actions.
        val current = SettingsUiState(
            profiles = listOf(gemini, custom),
            activeProfile = custom,
            apiKeyMasked = "sk-f...flow",
            waterCupSizeMl = 300,
        )
        // Snapshot the hydrate read before those actions.
        val incoming = SettingsUiState(
            profiles = listOf(gemini),
            activeProfile = gemini,
            apiKeyMasked = "AQ.A...lyig",
            waterCupSizeMl = 400,
        )

        // No tracked settings write in flight: the wholesale path used to clobber.
        val wholesale = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 0)
        assertEquals(custom, wholesale.activeProfile)
        assertEquals(listOf(gemini, custom), wholesale.profiles)
        assertEquals("sk-f...flow", wholesale.apiKeyMasked)
        assertEquals(400, wholesale.waterCupSizeMl) // hydration still wins for other fields

        val merged = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 1)
        assertEquals(custom, merged.activeProfile)
        assertEquals("sk-f...flow", merged.apiKeyMasked)
    }

    /**
     * Codeberg #92: Settings → Home display "Full Nutrient Names" flipped and
     * then visually reverted. The toggle writes through [launchPref] without
     * bumping the write gen, and the store collector repaints it within a
     * frame — but the slow hydrate tail (weather, Health Connect, KeyStore)
     * commits afterwards from its pre-toggle snapshot and used to repaint the
     * stale home-display slice wholesale. Once the store collector has
     * painted, its value must win, exactly like the AI profile slice above.
     */
    @Test
    fun wholesaleHydration_keepsStorePaintedHomeDisplayOverStaleSnapshot() {
        val painted = SettingsUiState().homeDisplay.copy(fullNutrientNames = true)
        val current = SettingsUiState(homeDisplay = painted, waterCupSizeMl = 300)
        // Snapshot read before the toggle: the persisted write is not in it.
        val incoming = SettingsUiState(homeDisplay = SettingsUiState().homeDisplay, waterCupSizeMl = 400)

        val result = commitSettingsHydrate(
            current,
            incoming,
            writeGenAtStart = 0,
            writeGenNow = 0,
            storePaintedHomeDisplay = painted,
        )
        assertEquals(painted, result.homeDisplay)
        assertTrue(result.homeDisplay.fullNutrientNames)
        assertEquals(400, result.waterCupSizeMl) // hydration still wins for snapshot-driven fields
    }

    /** Cold start: before the collector's first paint the snapshot still paints (no default flash). */
    @Test
    fun wholesaleHydration_beforeFirstStorePaint_paintsSnapshotHomeDisplay() {
        val stored = SettingsUiState().homeDisplay.copy(stepGoal = 9_000)
        val current = SettingsUiState() // unpainted defaults
        val incoming = SettingsUiState(homeDisplay = stored)

        val result = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 0)
        assertEquals(stored, result.homeDisplay)
    }

    /**
     * Codeberg #203: a failed or slow hydrate profile read must not blank the
     * live profile slice. The store collector paints it, and the hydrate commit
     * keeps whatever the live state already holds.
     */
    @Test
    fun wholesaleHydration_keepsLiveProfileOverNullSnapshot() {
        val live = UserProfile(name = "live")
        val current = SettingsUiState(profile = live)
        val incoming = SettingsUiState(profile = null)

        val result = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 0)
        assertEquals(live, result.profile)
    }

    /** Cold start: before the collector's first paint the snapshot still paints the profile. */
    @Test
    fun wholesaleHydration_beforeFirstStorePaint_paintsSnapshotProfile() {
        val stored = UserProfile(name = "stored")
        val current = SettingsUiState()
        val incoming = SettingsUiState(profile = stored)

        val result = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 0)
        assertEquals(stored, result.profile)
    }

    /**
     * Codeberg #203: a wholesale settings hydration (e.g. a WebDAV sync apply)
     * commits from a snapshot read before the write, so the Trackers hub kept
     * the stale toggles for the life of the activity-scoped VM. Once the
     * tracker store collector has painted, its value must win, like home
     * display.
     */
    @Test
    fun wholesaleHydration_keepsStorePaintedTrackerPrefsOverStaleSnapshot() {
        val painted = emptyPreferences().toTrackerPrefs(json).copy(
            notificationsEnabled = true,
            waterTrackingEnabled = true,
            waterDailyGoalMl = 2_500,
            healthConnectEnabled = true,
        )
        val current = SettingsUiState(
            notificationsEnabled = true,
            waterTrackingEnabled = true,
            waterDailyGoalMl = 2_500,
        )
        // Snapshot read before the toggle: the persisted write is not in it.
        val incoming = SettingsUiState(
            notificationsEnabled = false,
            waterTrackingEnabled = false,
            waterDailyGoalMl = 2_000,
            healthConnectEnabled = false,
        )

        val result = commitSettingsHydrate(
            current,
            incoming,
            writeGenAtStart = 0,
            writeGenNow = 0,
            storePaintedTrackerPrefs = painted,
        )
        assertTrue(result.notificationsEnabled)
        assertTrue(result.waterTrackingEnabled)
        assertEquals(2_500, result.waterDailyGoalMl)
        assertTrue(result.healthConnectEnabled)
    }

    /** Cold start: before the collector's first paint the snapshot still paints the tracker slice. */
    @Test
    fun wholesaleHydration_beforeFirstStorePaint_paintsSnapshotTrackerPrefs() {
        val stored = emptyPreferences().toTrackerPrefs(json).copy(
            notificationsEnabled = true,
            waterDailyGoalMl = 2_500,
        )
        val current = SettingsUiState() // unpainted defaults
        val incoming = SettingsUiState().withTrackerPrefs(stored)

        val result = commitSettingsHydrate(current, incoming, writeGenAtStart = 0, writeGenNow = 0)
        assertTrue(result.notificationsEnabled)
        assertEquals(2_500, result.waterDailyGoalMl)
    }

    /** A19: a failed write undoes its own optimistic paint. */
    @Test
    fun failedWrite_revertsTheOptimisticPaint() {
        val before = SettingsUiState(waterTrackingEnabled = false)
        val optimistic = before.copy(waterTrackingEnabled = true)

        val result = revertIfUnchanged(current = optimistic, optimistic = optimistic, before = before)
        assertFalse(result.waterTrackingEnabled)
    }

    /** A19: a newer paint owns the state, so the failed write leaves it alone. */
    @Test
    fun failedWrite_keepsANewerPaint() {
        val before = SettingsUiState(waterTrackingEnabled = false)
        val optimistic = before.copy(waterTrackingEnabled = true)
        val newer = optimistic.copy(waterDailyGoalMl = 3_000)

        val result = revertIfUnchanged(current = newer, optimistic = optimistic, before = before)
        assertTrue(result.waterTrackingEnabled)
        assertEquals(3_000, result.waterDailyGoalMl)
    }
}
