package app.chompass.data

import android.app.Application
import app.chompass.models.DailyNote
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Daily notes (#58a): the id is deterministic per date (so upsert-by-id ==
 * upsert-by-date and sync tombstones collapse), set updates in place, an empty
 * text clears instead of storing a blank record, delete is idempotent, and
 * writes stay month-scoped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NotesRepositoryTest {
    @get:Rule val freshDataStore = FreshDataStoreRule()
    private fun repo(prefs: PreferencesStore) = NotesRepository(prefs)

    @Test
    fun `id is stable per date and format matches the PWA scheme`() = runBlocking {
        val day = LocalDate.of(2026, 7, 24)
        val a = DailyNote.idFor(day)
        val b = DailyNote.idFor(day)
        assertEquals(a, b)
        // Day count since epoch in the low 48 bits: 2026-07-24 -> 0x50b2.
        assertEquals("00000000-0000-0000-0000-0000000050b2", a.toString())
        // Different day, different id.
        assertTrue(DailyNote.idFor(day.plusDays(1)) != a)
    }

    @Test
    fun `set upserts in place per day`() = runBlocking {
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val r = repo(prefs)
        val day = LocalDate.of(2026, 8, 3)

        r.setNote(day, "first draft")
        assertEquals("first draft", r.noteFor(day)?.text)
        val firstId = r.noteFor(day)?.id

        r.setNote(day, "revised")
        val notes = prefs.noteEntries.first()
        assertEquals(1, notes.size)
        assertEquals(firstId, notes[0].id)
        assertEquals(day, notes[0].date)
        assertEquals("revised", notes[0].text)
    }

    @Test
    fun `blank text clears the day note`() = runBlocking {
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val r = repo(prefs)
        val day = LocalDate.of(2026, 8, 3)

        r.setNote(day, "keep this")
        r.setNote(day, "   ")
        assertNull(r.noteFor(day))
        assertEquals(0, prefs.noteEntries.first().size)

        // And deleting an absent day is a no-op.
        r.deleteNote(day)
        r.deleteNote(day.plusDays(1))
        assertEquals(0, prefs.noteEntries.first().size)
    }

    @Test
    fun `text is capped at the max length`() = runBlocking {
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val r = repo(prefs)
        val day = LocalDate.of(2026, 8, 3)

        r.setNote(day, "x".repeat(DailyNote.MAX_TEXT_LENGTH + 500))
        assertEquals(DailyNote.MAX_TEXT_LENGTH, r.noteFor(day)?.text?.length)
    }

    @Test
    fun `notes are month-scoped and isolated per day`() = runBlocking {
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val r = repo(prefs)

        r.setNote(LocalDate.of(2026, 7, 31), "july")
        r.setNote(LocalDate.of(2026, 8, 1), "august")
        r.setNote(LocalDate.of(2026, 8, 2), "august 2")

        val notes = prefs.noteEntries.first()
        assertEquals(3, notes.size)
        assertEquals("july", r.noteFor(LocalDate.of(2026, 7, 31))?.text)
        assertEquals("august", r.noteFor(LocalDate.of(2026, 8, 1))?.text)

        r.deleteNote(LocalDate.of(2026, 8, 1))
        assertEquals(2, prefs.noteEntries.first().size)
        assertNull(r.noteFor(LocalDate.of(2026, 8, 1)))
    }

    @Test
    fun `stable id survives a full replace`() = runBlocking {
        // Mirrors the sync/import path: setNoteEntries replaces the whole set;
        // the deterministic id keeps "the note for the day" identifiable.
        val prefs = PreferencesStore(RuntimeEnvironment.getApplication())
        val day = LocalDate.of(2026, 8, 3)
        val r = repo(prefs)
        r.setNote(day, "original")

        val imported = listOf(
            DailyNote(id = DailyNote.idFor(day), date = day, text = "from another device"),
        )
        prefs.setNoteEntries(imported)
        assertEquals("from another device", r.noteFor(day)?.text)
        assertEquals(DailyNote.idFor(day), r.noteFor(day)?.id)
    }

    /**
     * Codeberg #131. `date` used to default to `LocalDate.now()`, so the note
     * saved today matched the default and a `Json` that omits defaults left
     * the field out of the file. From the next day on it decoded as that
     * day's note.
     */
    @Test
    fun `a note saved today is stored with its date`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val r = repo(PreferencesStore(app))
        val today = LocalDate.now()

        r.setNote(today, "written today")

        val raw = File(app.filesDir, "chompass-buckets/notes/${YearMonth.from(today)}.json").readText()
        assertTrue("the stored row must carry its date: $raw", raw.contains("\"date\":\"$today\""))
    }

    /** Rows written before the fix carry no `date`; the day comes back from the id. */
    @Test
    fun `a stored row without a date reads as the day in its id`() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val day = LocalDate.of(2020, 3, 8)
        val root = File(app.filesDir, "chompass-buckets/notes").apply { mkdirs() }
        File(root, "${YearMonth.from(day)}.json").writeText(
            """[{"id":"${DailyNote.idFor(day)}","text":"old row"}]""",
        )
        val prefs = PreferencesStore(app)
        val r = repo(prefs)

        assertEquals(day, prefs.noteEntries.first().single().date)
        assertEquals("old row", r.noteFor(day)?.text)
        assertNull("an old row must not read as today's note", r.noteFor(LocalDate.now()))

        // Removing it must look in the month its id names.
        r.deleteNote(day)
        assertEquals(0, prefs.noteEntries.first().size)
    }

    /** Any id that is not a per-day id keeps the old behaviour: the date is today. */
    @Test
    fun `a note without a per-day id dates today`() {
        val id = UUID.randomUUID()
        assertEquals(LocalDate.now(), DailyNote(id = id, text = "x").date)
        assertNull(DailyNote.dateFor(id))
    }
}
