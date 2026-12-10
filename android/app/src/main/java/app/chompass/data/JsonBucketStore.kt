package app.chompass.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.time.YearMonth
import java.util.UUID

/**
 * File-backed JSON store for unbounded datasets that would otherwise bloat the
 * single DataStore preferences proto (which every `edit` rewrites in full).
 *
 * Data is split one file per calendar month (`<root>/<yyyy-MM>.json`), so a
 * single-row write only re-encodes and atomically replaces that month's file —
 * the cost stops growing with lifetime data, unlike a whole-proto rewrite.
 * Same month-bucket mental model (and migration discipline) as the food
 * buckets in PreferencesStoreFood.
 *
 * - All I/O runs on [Dispatchers.IO]; callers never block the main thread.
 * - Writes are tmp-file + atomic rename, serialized per store by a [Mutex].
 * - Reads go through an in-memory cache; flows re-emit only when the month
 *   they observe actually changes (single-process app, every writer goes
 *   through this store, so the cache cannot go stale).
 * - Decode failures are lenient (empty month, or the readable rows of a
 *   partially unreadable one), matching listPref semantics — a corrupt file
 *   must not take the app down. Before any write replaces or deletes a file
 *   that could not be fully decoded, its raw bytes are copied aside
 *   (PersistedJsonGuard), so leniency never turns into a silent wipe.
 */
internal class JsonBucketStore<T>(
    private val root: File,
    private val json: Json,
    private val serializer: KSerializer<T>,
    private val idOf: (T) -> UUID,
    private val order: Comparator<T>? = null,
) {
    private val io = Dispatchers.IO
    private val mutex = Mutex()
    private val listSerializer = ListSerializer(serializer)
    private val cache = MutableStateFlow<Map<YearMonth, List<T>>>(emptyMap())

    /**
     * Months whose file could not be (fully) decoded. Reads serve the decoded
     * subset (empty for a fully unreadable file), but the raw bytes must be
     * copied aside before any write replaces or deletes the file. Guarded by
     * [mutex].
     */
    private val needsPreservation = mutableSetOf<YearMonth>()
    private val archive by lazy { CorruptBlobArchive(File(root, CorruptBlobArchive.DIRECTORY_NAME)) }

    private fun monthFile(month: YearMonth): File = File(root, "$month.json")

    // -- Reads ------------------------------------------------------------

    /**
     * Ensures [months] are in the in-memory cache, loading any missing month
     * file from disk exactly once.
     */
    suspend fun warm(months: Collection<YearMonth>) = mutex.withLock {
        val missing = months.filter { it !in cache.value }
        if (missing.isEmpty()) return
        val loaded = loadMissingLocked(missing)
        cache.value = cache.value + loaded
    }

    /** One month's entries, from the cache (loaded on first access). */
    suspend fun readMonth(month: YearMonth): List<T> {
        warm(listOf(month))
        return cache.value[month].orEmpty()
    }

    /** Reactive single-month read; re-emits only when that month changes. */
    fun monthFlow(month: YearMonth): Flow<List<T>> = flow {
        warm(listOf(month))
        emitAll(cache.map { it[month].orEmpty() }.distinctUntilChanged())
    }

    /** Reactive merged read of exactly [months], in that order; re-emits only
     *  when one of those months changes. Used for date-window reads (e.g. the
     *  Add Food hub's 30/90-day windows) that must not decode the whole history. */
    fun monthsFlow(months: Collection<YearMonth>): Flow<List<T>> = flow {
        val ordered = months.toList()
        warm(ordered)
        emitAll(cache.map { prefs -> ordered.flatMap { prefs[it].orEmpty() } }.distinctUntilChanged())
    }

    /** Full history across every month file on disk, oldest month first. */
    suspend fun readAll(): List<T> = mutex.withLock {
        val onDisk = monthsOnDiskLocked()
        warmLocked(onDisk)
        cache.value.toSortedMap().values.flatten()
    }

    /** Reactive full-history read; re-emits when this dataset changes. */
    fun allFlow(): Flow<List<T>> = flow {
        mutex.withLock {
            warmLocked(monthsOnDiskLocked())
        }
        emitAll(cache.map { it.toSortedMap().values.flatten() })
    }

    /** Month files present on disk (sorted). */
    suspend fun monthsOnDisk(): List<YearMonth> = mutex.withLock { monthsOnDiskLocked() }

    // -- Writes -----------------------------------------------------------

    /**
     * Merges upserts (by id) and/or removals (by id) into exactly the named
     * months, writing only the files that actually changed. A month whose
     * merged content is empty is removed from disk. No-op months (e.g. an
     * import that changes nothing) skip file I/O entirely.
     */
    suspend fun applyChanges(
        upsertsByMonth: Map<YearMonth, List<T>> = emptyMap(),
        removalIdsByMonth: Map<YearMonth, Set<UUID>> = emptyMap(),
    ) {
        if (upsertsByMonth.isEmpty() && removalIdsByMonth.isEmpty()) return
        mutex.withLock {
            val months = upsertsByMonth.keys + removalIdsByMonth.keys
            // Merge against what is actually on disk, not an empty default:
            // a month that was never warmed must load its file first.
            warmLocked(months.toList())
            var next = cache.value
            for (month in months) {
                val existing = cache.value[month].orEmpty()
                val removals = removalIdsByMonth[month].orEmpty()
                val kept = if (removals.isEmpty()) existing else existing.filterNot { idOf(it) in removals }
                val upserts = upsertsByMonth[month].orEmpty()
                val byId = kept.associateByTo(LinkedHashMap()) { idOf(it) }
                for (entry in upserts) byId[idOf(entry)] = entry
                val merged = if (order != null) byId.values.sortedWith(order) else byId.values.toList()
                if (merged == existing) continue
                writeFileLocked(month, merged)
                next = if (merged.isEmpty()) next - month else next + (month to merged)
            }
            cache.value = next
        }
    }

    /** Full dataset replace: [byMonth] becomes the entire content. Months on
     *  disk that are absent from [byMonth] are deleted. A month that could not
     *  be (fully) decoded is preserved first — an import built from a lenient
     *  read must not destroy the bytes it could not see. */
    suspend fun replaceAll(byMonth: Map<YearMonth, List<T>>) = mutex.withLock {
        val onDisk = monthsOnDiskLocked()
        warmLocked(onDisk.toList())
        for (month in onDisk - byMonth.keys) {
            preserveIfNeededLocked(month)
            monthFile(month).delete()
        }
        for ((month, entries) in byMonth) writeFileLocked(month, entries)
        cache.value = byMonth.mapValues { if (order != null) it.value.sortedWith(order) else it.value }
    }

    /** Deletes every month file; the dataset is empty afterwards. A month that
     *  could not be (fully) decoded is preserved first, like [replaceAll]. */
    suspend fun clear() = mutex.withLock {
        warmLocked(monthsOnDiskLocked())
        root.listFiles()?.forEach { file ->
            val month = runCatching { YearMonth.parse(file.name.removeSuffix(".json")) }.getOrNull()
            if (month != null) preserveIfNeededLocked(month)
            file.delete()
        }
        cache.value = emptyMap()
    }

    // -- Internals (callers hold the mutex) -------------------------------

    private suspend fun warmLocked(months: List<YearMonth>) {
        val missing = months.filter { it !in cache.value }
        if (missing.isEmpty()) return
        cache.value = cache.value + loadMissingLocked(missing)
    }

    private suspend fun monthsOnDiskLocked(): List<YearMonth> = withContext(io) {
        root.listFiles()
            ?.mapNotNull { file ->
                if (!file.isFile) return@mapNotNull null
                file.name.removeSuffix(".json").let {
                    runCatching { YearMonth.parse(it) }.getOrNull()
                }
            }
            ?.sorted()
            ?: emptyList()
    }

    private suspend fun decodeFileResult(month: YearMonth): Pair<List<T>, Boolean> = withContext(io) {
        val file = monthFile(month)
        if (!file.isFile) return@withContext emptyList<T>() to false
        when (val decoded = LenientJsonList.decode(json, serializer, file.readText())) {
            is PersistedListDecode.Corrupt -> emptyList<T>() to true
            is PersistedListDecode.Decoded -> decoded.items to (decoded.dropped > 0)
            PersistedListDecode.Missing -> emptyList<T>() to false
        }
    }

    /**
     * Decodes [missing] month files concurrently. Callers hold [mutex], so
     * merging the preservation flags back into [needsPreservation] here is
     * race-free even though the decodes themselves run in parallel.
     */
    private suspend fun loadMissingLocked(missing: List<YearMonth>): Map<YearMonth, List<T>> {
        if (missing.isEmpty()) return emptyMap()
        val decoded = coroutineScope {
            missing.map { month -> async(io) { month to decodeFileResult(month) } }.awaitAll()
        }
        val loaded = LinkedHashMap<YearMonth, List<T>>(decoded.size)
        for ((month, result) in decoded) {
            if (result.second) needsPreservation += month
            loaded[month] = result.first
        }
        return loaded
    }

    private suspend fun writeFileLocked(month: YearMonth, entries: List<T>) = withContext(io) {
        preserveIfNeededLocked(month)
        if (entries.isEmpty()) {
            monthFile(month).delete()
            return@withContext
        }
        root.mkdirs()
        val target = monthFile(month)
        val tmp = File(root, "$month.json.tmp")
        tmp.writeText(json.encodeToString(listSerializer, entries))
        // renameTo is an atomic rename(2) on Android and replaces the target;
        // a stale tmp from a crashed write is ignored by every reader.
        if (!tmp.renameTo(target)) {
            throw IOException("bucket write failed for $target")
        }
    }

    /**
     * Preserves a flagged month's raw bytes before they are replaced or
     * deleted. Fails closed: throws when no copy could be written, so the
     * only copy is never destroyed (upstream fud-ai 736f25fc). Callers hold
     * [mutex].
     */
    private suspend fun preserveIfNeededLocked(month: YearMonth) = withContext(io) {
        if (month !in needsPreservation) return@withContext
        val source = monthFile(month)
        if (source.isFile) {
            archive.preserveFile(source)
                ?: throw IOException("refusing to replace unreadable ${source.name}: backup copy failed")
        }
        needsPreservation -= month
    }
}
