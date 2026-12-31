package app.chompass.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import app.chompass.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import app.chompass.data.KeyStore
import app.chompass.data.PreferencesStore
import app.chompass.data.SyncRevision
import app.chompass.export.SyncDocument
import app.chompass.export.SyncMerge
import app.chompass.models.BodyFatEntry
import app.chompass.models.BodyMeasurement
import app.chompass.models.BodyCompositionEntry
import app.chompass.models.CaffeineEntry
import app.chompass.models.DailyNote
import app.chompass.models.FoodEntry
import app.chompass.models.GoalJournal
import app.chompass.models.NicotineEntry
import app.chompass.models.Recipe
import app.chompass.models.WaterEntry
import app.chompass.models.WeightEntry
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

/**
 * Builds / applies sync-1.0 documents and optionally exchanges them over user-hosted WebDAV.
 */
class SyncRepository(
    private val prefs: PreferencesStore,
    private val keyStore: KeyStore? = null,
    private val webDav: WebDavClient = WebDavClient(),
    private val appContext: Context,
    /** Local photo bytes + hashing for the opt-in WebDAV photo phase (#122). */
    private val imageStore: app.chompass.services.FoodImageStore? = null,
    /** Debounced revision flush scope; defaults to a standalone IO scope for tests. */
    private val scope: kotlinx.coroutines.CoroutineScope =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
    /** Deferred KeyStore (cold-start: AppContainer passes { keyStore }). */
    private val keyStoreProvider: (() -> KeyStore?)? = null,
) {
    init {
        require(keyStore != null || keyStoreProvider != null) {
            "SyncRepository requires a KeyStore"
        }
    }

    private val resolvedKeyStore: KeyStore
        get() = checkNotNull(keyStoreProvider?.invoke() ?: keyStore) { "SyncRepository requires a KeyStore" }

    // KeyStore init does file I/O and callers sit on main (lifecycleScope from
    // onStart, settings UI), so resolving it must not happen there.
    private suspend fun webDavPassword(): String =
        withContext(Dispatchers.IO) { resolvedKeyStore.webDavPassword().orEmpty() }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // Sync revisions in memory, flushed to prefs in one debounced write.
    // The old per-touch path decoded the whole map, re-encoded it, and
    // rewrote the DataStore proto inside every save.
    private val revisionsMutex = kotlinx.coroutines.sync.Mutex()
    // Serializes prefs writes of the revision map only. Lock order is always
    // this mutex before revisionsMutex, so a wipe overwrite cannot land
    // before an in-flight flush write of the pre-wipe map.
    private val revisionsWriteMutex = kotlinx.coroutines.sync.Mutex()
    private var revisionsCache: MutableMap<String, SyncRevision>? = null
    private var revisionsDirty = false
    private var revisionsFlushJob: kotlinx.coroutines.Job? = null

    private suspend fun revisionsLocked(): MutableMap<String, SyncRevision> {
        revisionsCache?.let { return it }
        val loaded = separateFavoriteRevisions(prefs.syncRevisions.first()).toMutableMap()
        revisionsCache = loaded
        return loaded
    }

    /** Current revisions including unflushed touches (export path). */
    companion object {
        private const val REVISIONS_FLUSH_DEBOUNCE_MS = 250L
    }
    suspend fun currentRevisions(): Map<String, SyncRevision> =
        revisionsMutex.withLock { HashMap(revisionsLocked()) }

    /** Persist pending revision touches. No-op when nothing changed. */
    suspend fun flushRevisions() {
        revisionsWriteMutex.withLock {
            val snapshot = revisionsMutex.withLock {
                val cache = revisionsCache ?: return
                if (!revisionsDirty) return
                HashMap(cache)
            }
            // Cleared only after the write lands: a failed write keeps the
            // dirty flag, so the next touch or flush retries it instead of
            // silently losing the tombstones. A touch during the write
            // changes the cache away from the snapshot and also stays dirty.
            prefs.setSyncRevisions(snapshot)
            revisionsMutex.withLock {
                if (revisionsCache == snapshot) revisionsDirty = false
            }
        }
    }

    private fun scheduleRevisionsFlush() {
        revisionsFlushJob?.cancel()
        revisionsFlushJob = scope.launch {
            kotlinx.coroutines.delay(REVISIONS_FLUSH_DEBOUNCE_MS)
            // A failed flush keeps revisionsDirty set; the next touch
            // schedules another attempt. Swallow here so the debounce job
            // never surfaces as an uncaught exception.
            runCatching { flushRevisions() }
        }
    }

    /** Revisions written since the [baseline] copy was taken. */
    private suspend fun revisionsChangedSince(baseline: Map<String, SyncRevision>): Map<String, SyncRevision> =
        revisionsMutex.withLock { revisionsLocked().filter { (key, revision) -> baseline[key] != revision } }

    /**
     * Replace the revision map after a sync apply and persist now. Edits and
     * deletes recorded since [baseline] stay, or the next sync reverts them.
     */
    private suspend fun replaceRevisions(revisions: Map<String, SyncRevision>, baseline: Map<String, SyncRevision>) {
        revisionsFlushJob?.cancel()
        revisionsMutex.withLock {
            val changed = revisionsLocked().filter { (key, revision) -> baseline[key] != revision }
            revisionsCache = (revisions + changed).toMutableMap()
            revisionsDirty = true
        }
        flushRevisions()
    }

    /**
     * Install wipe tombstones as the revision map and persist them at once.
     * Delete-all-data calls this after clearing prefs: the pending debounced
     * flush is cancelled, the in-memory cache is reset to the tombstones, and
     * the write goes through revisionsWriteMutex, so neither a queued flush
     * nor a later touch can resurrect the wiped rows over the tombstones.
     * Deletes skip the debounce on purpose. A process kill inside the 250 ms
     * window would lose a live touch with nothing to backfill it, so a wipe
     * must reach prefs before this returns.
     */
    suspend fun applyWipeTombstones(tombstones: Map<String, SyncRevision>) {
        revisionsFlushJob?.cancel()
        revisionsFlushJob = null
        revisionsWriteMutex.withLock {
            revisionsMutex.withLock {
                revisionsCache = tombstones.toMutableMap()
                revisionsDirty = true
            }
            prefs.setSyncRevisions(tombstones)
            revisionsMutex.withLock {
                if (revisionsCache == tombstones) revisionsDirty = false
            }
        }
    }

    private suspend fun recordRevision(id: UUID, kind: String, deleted: Boolean) {
        if (!syncConfigured()) return
        val now = Instant.now().toString()
        revisionsMutex.withLock {
            revisionsLocked()[SyncDocument.revisionKey(id.toString(), kind)] = SyncRevision(
                updatedAt = now,
                deletedAt = if (deleted) now else null,
                kind = kind,
            )
            revisionsDirty = true
        }
        if (deleted) {
            // A tombstone reaches prefs at once, ahead of the debounce kept
            // for live touches. A kill inside the 250 ms window loses it and
            // nothing backfills a lost tombstone. The web twin (#216) flushes
            // deletes immediately for the same reason.
            try {
                flushRevisions()
            } catch (e: kotlinx.coroutines.CancellationException) {
                scheduleRevisionsFlush()
                throw e
            } catch (e: Throwable) {
                // The dirty flag stays set, so the debounced retry persists it.
                scheduleRevisionsFlush()
            }
        } else {
            scheduleRevisionsFlush()
        }
    }

    sealed class SyncResult {
        data class Success(val message: String) : SyncResult()
        data class Failed(val message: String) : SyncResult()
    }

    suspend fun exportDocumentJson(
        zone: ZoneId = ZoneId.systemDefault(),
        emitPhotos: Boolean = true,
    ): String = withContext(Dispatchers.IO) {
        // Photo refs only ever leave the device when the user opted in (#122);
        // when gated off they drop out of the doc and the version falls back to 1.3.
        val withPhotos = emitPhotos && prefs.webDavPhotosEnabled.first()
        val food = prefs.foodEntries.first().let { list ->
            if (withPhotos) list else list.map { it.copy(photoFilenames = emptyList()) }
        }
        val favorites = prefs.favoriteFoodEntries.first().let { list ->
            if (withPhotos) list else list.map { it.copy(photoFilenames = emptyList()) }
        }
        val revisions = currentRevisions()
        SyncDocument.buildJson(
            foodEntries = food,
            favorites = favorites,
            weights = prefs.weightEntries.first(),
            bodyFats = prefs.bodyFatEntries.first(),
            measurements = prefs.bodyMeasurements.first(),
            compositions = prefs.bodyCompositions.first(),
            water = prefs.waterEntries.first(),
            dailyNotes = prefs.noteEntries.first(),
            nicotine = prefs.nicotineEntries.first(),
            caffeine = prefs.caffeineEntries.first(),
            recipes = prefs.recipes.first(),
            goalJournal = prefs.goalJournal.first(),
            revisions = revisions.mapValues { (_, rev) ->
                SyncDocument.Revision(rev.updatedAt, rev.deletedAt, rev.kind)
            },
            zone = zone,
        )
    }

    /**
     * How many entries of [jsonText] this device deleted after the file was
     * written. A plain import leaves those deleted, so the caller asks first.
     */
    suspend fun countDeletedSince(jsonText: String, zone: ZoneId = ZoneId.systemDefault()): Int =
        withContext(Dispatchers.IO) {
            val file = (SyncDocument.parse(jsonText, zone) as? SyncDocument.ParseResult.Success)?.parsed
                ?: return@withContext 0
            SyncDocument.countRowsDeletedSince(file.raw, deletionTimes())
        }

    private suspend fun deletionTimes(): Map<String, String> =
        currentRevisions().filterValues { it.deletedAt != null }.mapValues { (_, revision) -> revision.updatedAt }

    /**
     * [restoreDeleted] brings back rows this device deleted after the file was
     * written, e.g. a backup after a diary reset. They count as edited now, so
     * the next WebDAV sync does not delete them again.
     */
    suspend fun importDocumentJson(
        jsonText: String,
        zone: ZoneId = ZoneId.systemDefault(),
        restoreDeleted: Boolean = false,
    ): SyncResult = withContext(Dispatchers.IO) {
        val localJson = exportDocumentJson(zone)
        val remoteParsed = SyncDocument.parse(jsonText, zone)
        if (remoteParsed !is SyncDocument.ParseResult.Success) {
            return@withContext SyncResult.Failed(
                when (remoteParsed) {
                    is SyncDocument.ParseResult.Malformed -> remoteParsed.reason
                    else -> appContext.getString(R.string.sync_error_unsupported_file)
                },
            )
        }
        val localParsed = SyncDocument.parse(localJson, zone)
        val localRaw = (localParsed as? SyncDocument.ParseResult.Success)?.parsed?.raw
            ?: remoteParsed.parsed.raw
        val fileRaw = if (restoreDeleted) {
            SyncDocument.reviveDeletedRows(remoteParsed.parsed.raw, deletionTimes(), Instant.now().toString())
        } else {
            remoteParsed.parsed.raw
        }
        val merged = SyncDocument.mergeRawDocuments(localRaw, fileRaw)
        applyMergedDocument(
            json.encodeToString(JsonObject.serializer(), merged),
            zone,
            local = (localParsed as? SyncDocument.ParseResult.Success)?.parsed,
        )
    }

    /**
     * Opt-in foreground auto-sync: at most once per local calendar day when WebDAV is configured.
     * Returns null when skipped; otherwise the result of [syncNow].
     */
    suspend fun maybeAutoSyncWebDav(zone: ZoneId = ZoneId.systemDefault()): SyncResult? {
        val url = normalizeWebDavUrl(prefs.webDavUrl.first())
        val user = prefs.webDavUsername.first().trim()
        val today = LocalDate.now(zone)
        // Password is part of "configured", but reading it resolves the
        // KeyStore. Gate on enabled plus URL/user and the once-a-day rule
        // first, so a skipped open never pays for KeyStore init.
        if (!shouldAutoRunOnOpen(
                enabled = prefs.webDavEnabled.first(),
                configured = url.isNotEmpty() && user.isNotEmpty(),
                today = today,
                lastRunAtIso = prefs.lastSyncAt.first(),
                lastAutoRunDayIso = prefs.webDavAutoSyncDay.first(),
                zone = zone,
            )
        ) {
            return null
        }
        if (webDavPassword().isEmpty()) return null
        prefs.setWebDavAutoSyncDay(today.toString())
        return syncNow(zone)
    }

    /**
     * Opt-in foreground local backup: at most once per local calendar day when a
     * folder is chosen. Returns null when skipped; otherwise the result of [backupLocalFileNow].
     */
    suspend fun maybeAutoBackupLocalFile(zone: ZoneId = ZoneId.systemDefault()): SyncResult? {
        val treeUri = prefs.localBackupTreeUri.first()
        val today = LocalDate.now(zone)
        val enabled = prefs.localBackupEnabled.first() && prefs.localBackupAutoEnabled.first()
        if (!shouldAutoRunOnOpen(
                enabled = enabled,
                configured = treeUri.isNotBlank(),
                today = today,
                lastRunAtIso = prefs.lastLocalBackupAt.first(),
                lastAutoRunDayIso = prefs.localBackupAutoDay.first(),
                zone = zone,
            )
        ) {
            return null
        }
        prefs.setLocalBackupAutoDay(today.toString())
        return backupLocalFileNow(zone)
    }

    /**
     * Writes the current document to Chompass-sync.json in the chosen folder,
     * replacing the previous backup. Photos stay out: their bytes live in app
     * storage, so a file outside it must not advertise refs it does not carry.
     */
    suspend fun backupLocalFileNow(zone: ZoneId = ZoneId.systemDefault()): SyncResult {
        val treeUri = prefs.localBackupTreeUri.first()
        if (treeUri.isBlank()) {
            return SyncResult.Failed(appContext.getString(R.string.sync_error_configure_local))
        }
        if (!prefs.localBackupEnabled.first()) {
            return SyncResult.Failed(appContext.getString(R.string.sync_error_local_backup_disabled))
        }
        return try {
            val tree = Uri.parse(treeUri)
            LocalBackupFile.write(appContext, tree, exportDocumentJson(zone, emitPhotos = false))
            prefs.setLastLocalBackupAt(Instant.now().toString())
            SyncResult.Success(appContext.getString(R.string.sync_success_local_backup))
        } catch (t: Throwable) {
            SyncResult.Failed(
                appContext.getString(
                    R.string.error_local_backup_failed,
                    t.localizedMessage ?: appContext.getString(R.string.error_unknown),
                ),
            )
        }
    }

    suspend fun syncNow(
        zone: ZoneId = ZoneId.systemDefault(),
        onStatus: ((String) -> Unit)? = null,
    ): SyncResult {
        val url = normalizeWebDavUrl(prefs.webDavUrl.first())
        val user = prefs.webDavUsername.first().trim()
        val password = webDavPassword()
        if (url.isEmpty() || user.isEmpty() || password.isEmpty()) {
            return SyncResult.Failed(appContext.getString(R.string.sync_error_configure_webdav))
        }
        return try {
            backfillRevisionsIfNeeded()
            val remote = webDav.get(url, user, password)
            val remoteBody = remote.body
            val remoteParsed = withContext(Dispatchers.IO) {
                if (remote.notFound || remoteBody.isNullOrBlank()) {
                    null
                } else {
                    SyncDocument.parse(remoteBody, zone) as? SyncDocument.ParseResult.Success
                }
            }
            if (!remote.notFound && !remoteBody.isNullOrBlank() && remoteParsed == null) {
                return SyncResult.Failed(appContext.getString(R.string.sync_error_remote_invalid))
            }
            val localJson = exportDocumentJson(zone)
            val localParsed = withContext(Dispatchers.IO) {
                SyncDocument.parse(localJson, zone) as? SyncDocument.ParseResult.Success
            }
            val mergedRaw = if (remoteParsed == null) {
                null
            } else {
                if (localParsed == null) {
                    return SyncResult.Failed(appContext.getString(R.string.sync_error_build_local_doc))
                }
                withContext(Dispatchers.IO) {
                    SyncDocument.mergeRawDocuments(localParsed.parsed.raw, remoteParsed.parsed.raw)
                }
            }
            val mergedJson = withContext(Dispatchers.IO) {
                mergedRaw?.let { json.encodeToString(JsonObject.serializer(), it) } ?: localJson
            }
            // No-change sync: the merged document is exactly the local one,
            // so applying it would only rewrite every dataset with itself.
            // Skip the apply; the photo phase and PUT below still run.
            val apply = if (mergedRaw != null && mergedRaw == localParsed?.parsed?.raw) {
                SyncResult.Success(appContext.getString(R.string.sync_success_applied))
            } else {
                applyMergedDocument(mergedJson, zone, local = localParsed?.parsed)
            }
            if (apply is SyncResult.Failed) return apply

            // --- Photo phase (#122), before the doc PUT: downloads fill local
            // files for advertised refs, uploads PUT local bytes under
            // content-addressed refs and only then stamp refs + revisions, so
            // the doc never advertises a file the server does not have.
            val photosActive = photosActive(url)
            if (photosActive) {
                onStatus?.invoke(appContext.getString(R.string.sync_photos_syncing))
                if (syncPhotoFiles(url, user, password)) {
                    return SyncResult.Failed(appContext.getString(R.string.sync_photos_failed))
                }
            }

            // localRaw AFTER the photo phase so fresh refs + touched revisions ride the PUT.
            val localJsonForPut = exportDocumentJson(zone, emitPhotos = photosActive)
            val mergedForPut = withContext(Dispatchers.IO) {
                val localParsedForPut =
                    SyncDocument.parse(localJsonForPut, zone) as? SyncDocument.ParseResult.Success
                when {
                    localParsedForPut == null -> null
                    remoteParsed == null -> localJsonForPut
                    else -> json.encodeToString(
                        JsonObject.serializer(),
                        SyncDocument.mergeRawDocuments(localParsedForPut.parsed.raw, remoteParsed.parsed.raw),
                    )
                }
            } ?: return SyncResult.Failed(appContext.getString(R.string.sync_error_local_rebuild_failed))

            var etag = remote.etag
            var put = webDav.put(url, user, password, mergedForPut, webDavPutMode(remote.etag, remote.notFound))
            if (put.conflict) {
                val again = webDav.get(url, user, password)
                val localJsonForRetry = exportDocumentJson(zone, emitPhotos = photosActive)
                val localParsed = withContext(Dispatchers.IO) {
                    SyncDocument.parse(localJsonForRetry, zone) as? SyncDocument.ParseResult.Success
                } ?: return SyncResult.Failed(appContext.getString(R.string.sync_error_local_rebuild_failed))
                val remoteParsed = withContext(Dispatchers.IO) {
                    SyncDocument.parse(again.body.orEmpty(), zone) as? SyncDocument.ParseResult.Success
                } ?: return SyncResult.Failed(appContext.getString(R.string.sync_error_remote_invalid_conflict))
                val retryJson = withContext(Dispatchers.IO) {
                    json.encodeToString(
                        JsonObject.serializer(),
                        SyncDocument.mergeRawDocuments(localParsed.parsed.raw, remoteParsed.parsed.raw),
                    )
                }
                val retryApply = applyMergedDocument(retryJson, zone, local = localParsed.parsed)
                if (retryApply is SyncResult.Failed) return retryApply
                put = webDav.put(url, user, password, retryJson, webDavPutMode(again.etag, again.notFound))
                // Broken/weak ETags (or CORS-hidden ones on some stacks) can 412 forever;
                // after a fresh merge, overwrite once without preconditions.
                if (put.conflict) {
                    put = webDav.put(url, user, password, retryJson, WebDavPutMode.Unconditional)
                }
                if (put.conflict) return SyncResult.Failed(appContext.getString(R.string.sync_error_conflict_persisted))
                etag = put.etag ?: again.etag
            } else {
                etag = put.etag ?: etag
            }
            prefs.setLastSyncAt(Instant.now().toString())
            prefs.setLastSyncEtag(etag)
            SyncResult.Success(appContext.getString(R.string.sync_success_synced))
        } catch (t: Throwable) {
            SyncResult.Failed(t.localizedMessage ?: appContext.getString(R.string.error_webdav_sync_failed))
        }
    }

    /** The photo phase runs only when opted in, on an allowed network, with a parseable URL (#122). */
    private suspend fun photosActive(url: String): Boolean {
        if (imageStore == null) return false
        if (!prefs.webDavPhotosEnabled.first()) return false
        if (prefs.webDavPhotosWifiOnly.first() && photosBlockedByNetwork()) return false
        return url.contains('/')
    }

    /** True when the active network is missing, unvalidated, or metered — photo transfer not allowed. */
    private fun photosBlockedByNetwork(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = cm.activeNetwork ?: return true
        val caps = cm.getNetworkCapabilities(network) ?: return true
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /**
     * Opt-in photo transfer (#122). Downloads: advertised refs without a local
     * file fetch their bytes (404 keeps the ref — other devices still advertise
     * it; retried next sync; no revision touch, `imageFilename` is
     * wire-invisible). Uploads: each local photo is PUT under its
     * content-addressed ref; `photoFilenames` + a revision touch are written
     * only after a successful PUT, so the doc never advertises a missing file.
     * Returns true on a hard upload failure (caller aborts before the doc PUT).
     */
    private suspend fun syncPhotoFiles(url: String, user: String, password: String): Boolean {
        val store = imageStore ?: return false
        val photoBase = url.substringBeforeLast('/') + "/photos/"

        // The uploaded-ref cache belongs to one WebDAV URL; a switch resets it.
        var cached = prefs.webDavSyncedPhotos.first()
        if (prefs.webDavSyncedPhotosUrl.first() != url) {
            cached = emptySet()
            prefs.setWebDavSyncedPhotos(emptySet(), url)
        }

        // Downloads: refs advertised for entries without local bytes.
        val downloadedFood = mutableMapOf<UUID, DownloadedPhoto>()
        for (entry in prefs.foodEntries.first()) {
            val ref = entry.photoFilenames.firstOrNull() ?: continue
            if (entry.imageFilename != null) continue
            val bytes = try {
                webDav.getBinary(photoBase + ref.removePrefix("photos/"), user, password)
            } catch (t: Throwable) {
                continue // transient GET failure: ref stays, retried next sync
            } ?: continue // 404: keep the ref, never drop it
            // The row may have been deleted or given its own photo meanwhile.
            if (prefs.foodEntries.first().none { it.id == entry.id && it.awaitsPhoto(ref) }) continue
            val stored = store.storeBytes(bytes, entry.id) ?: continue
            downloadedFood[entry.id] = DownloadedPhoto(ref, stored)
            cached += ref // the bytes came from the server — no re-upload needed
        }
        attachDownloadedFoodPhotos(downloadedFood)

        // Same for favorites (own rows, own photos).
        val downloadedFavorites = mutableMapOf<UUID, DownloadedPhoto>()
        for (entry in prefs.favoriteFoodEntries.first()) {
            val ref = entry.photoFilenames.firstOrNull() ?: continue
            if (entry.imageFilename != null) continue
            val bytes = try {
                webDav.getBinary(photoBase + ref.removePrefix("photos/"), user, password)
            } catch (t: Throwable) {
                continue
            } ?: continue
            if (prefs.favoriteFoodEntries.first().none { it.id == entry.id && it.awaitsPhoto(ref) }) continue
            val stored = store.storeBytes(bytes, entry.id) ?: continue
            downloadedFavorites[entry.id] = DownloadedPhoto(ref, stored)
            cached += ref
        }
        attachDownloadedFavoritePhotos(downloadedFavorites)

        // Uploads: local bytes not known to be on the server yet.
        val refsUpdatedFood = mutableMapOf<UUID, UploadedPhoto>()
        val refsUpdatedFavorites = mutableMapOf<UUID, UploadedPhoto>()

        suspend fun uploadFor(entries: List<FoodEntry>, uploaded: MutableMap<UUID, UploadedPhoto>): Boolean {
            for (entry in entries) {
                val filename = entry.imageFilename ?: continue
                val file = store.file(filename)
                if (!file.canRead() || file.length() == 0L) continue
                val ref = app.chompass.services.FoodImageStore.contentRef(file) ?: continue
                if (ref !in cached) {
                    val first = try {
                        webDav.putBytes(photoBase + ref.removePrefix("photos/"), user, password, file.readBytes())
                    } catch (t: Throwable) {
                        return true
                    }
                    val put = if (first.conflict) {
                        try {
                            webDav.mkcol(photoBase, user, password)
                        } catch (t: Throwable) {
                            return true
                        }
                        try {
                            webDav.putBytes(photoBase + ref.removePrefix("photos/"), user, password, file.readBytes())
                        } catch (t: Throwable) {
                            return true
                        }
                    } else first
                    if (put.conflict) return true
                    cached += ref
                    prefs.setWebDavSyncedPhotos(cached, url)
                }
                // Stamp the ref only after a successful PUT; a changed photo
                // (re-pick overwrites the file) moves to the fresh ref.
                if (entry.photoFilenames.firstOrNull() != ref) {
                    uploaded[entry.id] = UploadedPhoto(filename, ref)
                }
            }
            return false
        }

        if (uploadFor(prefs.foodEntries.first(), refsUpdatedFood)) return true
        stampUploadedFoodRefs(refsUpdatedFood)
        if (uploadFor(prefs.favoriteFoodEntries.first(), refsUpdatedFavorites)) return true
        stampUploadedFavoriteRefs(refsUpdatedFavorites)
        return false
    }

    internal data class DownloadedPhoto(val ref: String, val filename: String)
    internal data class UploadedPhoto(val filename: String, val ref: String)

    private fun FoodEntry.awaitsPhoto(ref: String): Boolean =
        imageFilename == null && photoFilenames.firstOrNull() == ref

    // Photo transfers take as long as the network does, so the four writers
    // below patch only the photo fields of the rows as they are *now*. Writing
    // back the list read before the transfer reverted every entry logged,
    // edited or deleted meanwhile.

    internal suspend fun attachDownloadedFoodPhotos(photos: Map<UUID, DownloadedPhoto>) {
        patchFoodRows { row ->
            photos[row.id]?.takeIf { row.awaitsPhoto(it.ref) }?.let { row.copy(imageFilename = it.filename) }
        }
    }

    internal suspend fun attachDownloadedFavoritePhotos(photos: Map<UUID, DownloadedPhoto>) {
        patchFavoriteRows { row ->
            photos[row.id]?.takeIf { row.awaitsPhoto(it.ref) }?.let { row.copy(imageFilename = it.filename) }
        }
    }

    internal suspend fun stampUploadedFoodRefs(photos: Map<UUID, UploadedPhoto>) {
        val stamped = patchFoodRows { row ->
            photos[row.id]?.takeIf { row.imageFilename == it.filename }?.let { row.copy(photoFilenames = listOf(it.ref)) }
        }
        // Only rows that still exist: touching a deleted id would replace its tombstone.
        touchMany(stamped.map { it to "food" })
    }

    internal suspend fun stampUploadedFavoriteRefs(photos: Map<UUID, UploadedPhoto>) {
        val stamped = patchFavoriteRows { row ->
            photos[row.id]?.takeIf { row.imageFilename == it.filename }?.let { row.copy(photoFilenames = listOf(it.ref)) }
        }
        touchMany(stamped.map { it to "favorite" })
    }

    private suspend fun patchFoodRows(patch: (FoodEntry) -> FoodEntry?): List<UUID> {
        val patched = prefs.foodEntries.first().mapNotNull(patch)
        if (patched.isEmpty()) return emptyList()
        prefs.applyFoodEntryBucketChanges(upsertsByMonth = patched.groupBy { it.timestamp.monthBucket() })
        return patched.map { it.id }
    }

    private suspend fun patchFavoriteRows(patch: (FoodEntry) -> FoodEntry?): List<UUID> {
        val changed = mutableListOf<UUID>()
        val next = prefs.favoriteFoodEntries.first().map { row ->
            patch(row)?.also { changed += row.id } ?: row
        }
        if (changed.isNotEmpty()) prefs.setFavoritesAtomic(next)
        return changed
    }

    suspend fun touch(id: UUID, kind: String) {
        recordRevision(id, kind, deleted = false)
    }

    /**
     * Batched [touch] for bulk saves (progressive-meal Log meal / Copy From
     * Day): one in-memory map update for the whole batch (see the revision
     * cache at the top of this class).
     */
    suspend fun touchMany(updates: List<Pair<UUID, String>>) {
        if (updates.isEmpty() || !syncConfigured()) return
        val now = Instant.now().toString()
        revisionsMutex.withLock {
            val cache = revisionsLocked()
            updates.forEach { (id, kind) ->
                cache[SyncDocument.revisionKey(id.toString(), kind)] = SyncRevision(updatedAt = now, deletedAt = null, kind = kind)
            }
            revisionsDirty = true
        }
        scheduleRevisionsFlush()
    }

    suspend fun tombstone(id: UUID, kind: String) {
        recordRevision(id, kind, deleted = true)
    }

    /**
     * Whether revision tracking is meaningful: a WebDAV URL is set. Auto-sync
     * is a separate toggle; Sync Now still runs without it, so deletes must
     * tombstone or the next pull re-injects the row (#39). When false,
     * [touch]/[tombstone] are no-ops so logging never pays a full-file
     * DataStore write for a revision map nothing will consume.
     */
    private suspend fun syncConfigured(): Boolean =
        shouldTrackSyncRevisions(prefs.webDavUrl.first())

    /**
     * One-time repair for records created while WebDAV was disabled (or before
     * revision tracking existed): records a live revision for every current
     * row the revision map is missing, so a freshly-enabled sync uploads the
     * whole history instead of relying on wire-level timestamp fallbacks. Runs
     * only at sync time, never on the save path.
     */
    private suspend fun backfillRevisionsIfNeeded() {
        val rows = mutableListOf<Pair<UUID, String>>()
        fun track(id: UUID, kind: String) {
            rows += id to kind
        }
        prefs.foodEntries.first().forEach { track(it.id, "food") }
        prefs.favoriteFoodEntries.first().forEach { track(it.id, "favorite") }
        prefs.weightEntries.first().forEach { track(it.id, "weight") }
        prefs.bodyFatEntries.first().forEach { track(it.id, "bodyfat") }
        prefs.bodyMeasurements.first().forEach { track(it.id, "measure") }
        prefs.bodyCompositions.first().forEach { track(it.id, "composition") }
        prefs.waterEntries.first().forEach { track(it.id, "water") }
        prefs.noteEntries.first().forEach { track(it.id, "daily_note") }
        prefs.nicotineEntries.first().forEach { track(it.id, "nicotine") }
        prefs.caffeineEntries.first().forEach { track(it.id, "caffeine") }
        prefs.recipes.first().forEach { track(it.id, "recipe") }
        val now = Instant.now().toString()
        // Checked against the live map: a row deleted since the reads above
        // already has its tombstone there.
        revisionsMutex.withLock {
            val cache = revisionsLocked()
            for ((id, kind) in rows) {
                val key = SyncDocument.revisionKey(id.toString(), kind)
                if (key in cache) continue
                cache[key] = SyncRevision(updatedAt = now, deletedAt = null, kind = kind)
                revisionsDirty = true
            }
        }
        flushRevisions()
    }

    /** Tombstones every live sync row so a later sync of the same file cannot restore a wipe. */
    suspend fun tombstonesForWipe(now: Instant = Instant.now()): Map<String, SyncRevision> {
        val rows = mutableListOf<Pair<UUID, String>>()
        prefs.foodEntries.first().forEach { rows += it.id to "food" }
        prefs.favoriteFoodEntries.first().forEach { rows += it.id to "favorite" }
        prefs.weightEntries.first().forEach { rows += it.id to "weight" }
        prefs.bodyFatEntries.first().forEach { rows += it.id to "bodyfat" }
        prefs.bodyMeasurements.first().forEach { rows += it.id to "measure" }
        prefs.bodyCompositions.first().forEach { rows += it.id to "composition" }
        prefs.waterEntries.first().forEach { rows += it.id to "water" }
        prefs.noteEntries.first().forEach { rows += it.id to "daily_note" }
        prefs.nicotineEntries.first().forEach { rows += it.id to "nicotine" }
        prefs.caffeineEntries.first().forEach { rows += it.id to "caffeine" }
        prefs.recipes.first().forEach { rows += it.id to "recipe" }
        prefs.goalJournal.first().forEach { entry ->
            val date = GoalJournal.parseDateOrNull(entry.date) ?: return@forEach
            rows += GoalJournal.idFor(date) to "goal_journal"
        }
        return wipeTombstones(rows, now.toString())
    }

    /**
     * Revisions map for a diary reset (#207): current revisions minus the live
     * diary kinds, plus a fresh tombstone for every live diary row. Favorite
     * and recipe revisions stay live, and prior tombstones of any kind stay,
     * so install via [applyWipeTombstones] instead of replacing the map.
     */
    suspend fun diaryResetRevisions(now: Instant = Instant.now()): Map<String, SyncRevision> {
        val diaryKinds = setOf(
            "food", "weight", "bodyfat", "measure", "composition",
            "water", "daily_note", "nicotine", "caffeine", "goal_journal",
        )
        val kept = currentRevisions().filterValues { revision ->
            revision.deletedAt != null || revision.kind !in diaryKinds
        }
        val rows = mutableListOf<Pair<UUID, String>>()
        prefs.foodEntries.first().forEach { rows += it.id to "food" }
        prefs.weightEntries.first().forEach { rows += it.id to "weight" }
        prefs.bodyFatEntries.first().forEach { rows += it.id to "bodyfat" }
        prefs.bodyMeasurements.first().forEach { rows += it.id to "measure" }
        prefs.bodyCompositions.first().forEach { rows += it.id to "composition" }
        prefs.waterEntries.first().forEach { rows += it.id to "water" }
        prefs.noteEntries.first().forEach { rows += it.id to "daily_note" }
        prefs.nicotineEntries.first().forEach { rows += it.id to "nicotine" }
        prefs.caffeineEntries.first().forEach { rows += it.id to "caffeine" }
        prefs.goalJournal.first().forEach { entry ->
            val date = GoalJournal.parseDateOrNull(entry.date) ?: return@forEach
            rows += GoalJournal.idFor(date) to "goal_journal"
        }
        return kept + wipeTombstones(rows, now.toString())
    }

    /**
     * Tombstones every food row and persists them. "Clear food log" calls this
     * before it clears the rows: without the tombstones the next sync merges
     * the server's rows back in, and after a kill in between it finishes the
     * clear. Like a single delete, a no-op while WebDAV is not set up, so a
     * sync file can still restore the log there.
     */
    suspend fun tombstoneFoodLog(now: Instant = Instant.now()) {
        if (!syncConfigured()) return
        val tombstones = wipeTombstones(prefs.foodEntries.first().map { it.id to "food" }, now.toString())
        revisionsMutex.withLock {
            revisionsLocked().putAll(tombstones)
            revisionsDirty = true
        }
        flushRevisions()
    }

    /**
     * Revisions written after the [local] export the merge started from and
     * newer than what [merged] says about the same row: a delete or edit made
     * while the round-trip was in flight. Their rows must keep local state.
     */
    private fun revisionsNewerThanMerge(
        current: Map<String, SyncRevision>,
        local: SyncDocument.Parsed?,
        merged: SyncDocument.Parsed,
    ): Map<String, SyncRevision> {
        if (local == null) return emptyMap()
        val exported = wireUpdatedAt(local)
        val incoming = wireUpdatedAt(merged)
        return current.filter { (id, revision) ->
            val exportedAt = exported[id]
            val incomingAt = incoming[id]
            val changedSinceExport = when {
                exportedAt != null -> SyncMerge.compareUpdatedAt(revision.updatedAt, exportedAt) > 0
                // Not exported: a new row, or one logged and deleted since. A live
                // revision for a row only the server has is stale, not an edit.
                else -> revision.deletedAt != null || incomingAt == null
            }
            changedSinceExport &&
                (incomingAt == null || SyncMerge.compareUpdatedAt(revision.updatedAt, incomingAt) > 0)
        }
    }

    private fun wireUpdatedAt(doc: SyncDocument.Parsed): Map<String, String> = buildMap {
        doc.foodEntries.forEach { put(it.id, it.updatedAt) }
        doc.favorites.forEach { put(SyncDocument.revisionKey(it.id, "favorite"), it.updatedAt) }
        doc.weights.forEach { put(it.id, it.updatedAt) }
        doc.bodyFats.forEach { put(it.id, it.updatedAt) }
        doc.measurements.forEach { put(it.id, it.updatedAt) }
        doc.compositions.forEach { put(it.id, it.updatedAt) }
        doc.water.forEach { put(it.id, it.updatedAt) }
        doc.dailyNotes.forEach { put(it.id, it.updatedAt) }
        doc.nicotine.forEach { put(it.id, it.updatedAt) }
        doc.caffeine.forEach { put(it.id, it.updatedAt) }
        doc.recipes.forEach { put(it.id, it.updatedAt) }
        doc.goalJournal.forEach { put(it.id, it.updatedAt) }
    }

    internal suspend fun applyMergedDocument(
        jsonText: String,
        zone: ZoneId,
        local: SyncDocument.Parsed? = null,
    ): SyncResult = withContext(Dispatchers.IO) {
        val parsed = SyncDocument.parse(jsonText, zone)
        if (parsed !is SyncDocument.ParseResult.Success) {
            return@withContext SyncResult.Failed(appContext.getString(R.string.sync_error_merged_invalid))
        }
        val doc = parsed.parsed
        val revisionMap = mutableMapOf<String, SyncRevision>()
        val baseline = currentRevisions()
        // Rows the user edited or deleted since the export. Refreshed before
        // each dataset, because logging goes on while the merge is applied.
        var keepLocal = revisionsNewerThanMerge(baseline, local, doc)
        suspend fun refreshKeepLocal() {
            keepLocal = keepLocal + revisionsChangedSince(baseline)
        }

        fun track(id: String, updatedAt: String, deletedAt: String?, kind: String) {
            revisionMap[SyncDocument.revisionKey(id, kind)] = SyncRevision(updatedAt, deletedAt, kind)
        }

        // `imageFilename` never rides the wire (local bytes only); emoji only
        // ride the wire since the #34 fix, and photo refs only since sync-1.4
        // (#122) — rows merged from older docs lack both. Re-attach the local
        // visual fields before replacing, otherwise a sync/import drops every
        // food photo and emoji (#34).
        val localFood = prefs.foodEntries.first().associateBy { it.id }
        val localFavorites = prefs.favoriteFoodEntries.first().associateBy { it.id }

        refreshKeepLocal()
        val liveFood = doc.foodEntries.mapNotNull { wire ->
            track(wire.id, wire.updatedAt, wire.deletedAt, "food")
            wire.entry?.takeIf { wire.id !in keepLocal }?.let { reattachLocalFields(it, localFood, wire.planned, wire.hasBarcode) }
        }
        applyMergedFoodBuckets(liveFood, local?.foodEntries?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveFavorites = doc.favorites.mapNotNull { wire ->
            track(wire.id, wire.updatedAt, wire.deletedAt, "favorite")
            wire.entry?.takeIf { SyncDocument.revisionKey(wire.id, "favorite") !in keepLocal }?.let { reattachLocalFields(it, localFavorites, wire.planned, wire.hasBarcode) }
        }
        prefs.setFavoritesAtomic(
            mergeBlobWithDropSet(
                prefs.favoriteFoodEntries.first(),
                local?.favorites?.map { it.id }.orEmpty()
                    .filter { SyncDocument.revisionKey(it, "favorite") !in keepLocal },
                liveFavorites,
            ) { it.id },
        )

        refreshKeepLocal()
        val liveWeights = doc.weights.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "weight")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedWeightBuckets(liveWeights, local?.weights?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveBodyFat = doc.bodyFats.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "bodyfat")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedBodyFatBuckets(liveBodyFat, local?.bodyFats?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveMeasures = doc.measurements.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "measure")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedMeasurementBuckets(liveMeasures, local?.measurements?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveCompositions = doc.compositions.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "composition")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedCompositionBuckets(liveCompositions, local?.compositions?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveWater = doc.water.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "water")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedWaterBuckets(liveWater, local?.water?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveNotes = doc.dailyNotes.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "daily_note")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedNoteBuckets(liveNotes, local?.dailyNotes?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveNicotine = doc.nicotine.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "nicotine")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedNicotineBuckets(liveNicotine, local?.nicotine?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val liveCaffeine = doc.caffeine.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "caffeine")
            it.entry?.takeIf { _ -> it.id !in keepLocal }
        }
        applyMergedCaffeineBuckets(liveCaffeine, local?.caffeine?.map { it.id }.orEmpty() - keepLocal.keys)

        refreshKeepLocal()
        val localRecipes = prefs.recipes.first().associateBy { it.id }
        val liveRecipes = doc.recipes.mapNotNull {
            track(it.id, it.updatedAt, it.deletedAt, "recipe")
            it.entry?.takeIf { _ -> it.id !in keepLocal }?.let { recipe -> reattachRecipeFields(recipe, localRecipes) }
        }
        prefs.setRecipes(
            mergeBlobWithDropSet(
                prefs.recipes.first(),
                local?.recipes?.map { it.id }.orEmpty() - keepLocal.keys,
                liveRecipes,
            ) { it.id },
        )

        // Goal journal (#60): per-day LWW by updatedAtMillis (GoalJournal.merge
        // against the local list — the wire merge already collapsed ids), then
        // the 400-day prune. Rows absent from an older remote parse to [] and
        // merge to a no-op, so pre-#60 docs round-trip untouched.
        doc.goalJournal.forEach {
            track(it.id, it.updatedAt, it.deletedAt, "goal_journal")
        }
        val localJournal = prefs.goalJournal.first()
        val mergedJournal = GoalJournal.prune(
            GoalJournal.merge(localJournal, doc.goalJournal.mapNotNull { it.entry }),
            LocalDate.now(),
        )
        prefs.setGoalJournal(mergedJournal)

        replaceRevisions(revisionMap + keepLocal, baseline)
        SyncResult.Success(appContext.getString(R.string.sync_success_applied))
    }

    /**
     * Apply merged body-metric rows without [PreferencesStore.setWeightEntries]
     * replaceAll. Upsert the merged live set and drop only ids that were in the
     * local *export snapshot* and did not survive the merge. A weigh-in logged
     * after that snapshot (#63) is not in [localIds], so it stays.
     */
    private suspend fun applyMergedWeightBuckets(live: List<WeightEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.weightEntries.first()
        prefs.applyWeightBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedBodyFatBuckets(live: List<BodyFatEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.bodyFatEntries.first()
        prefs.applyBodyFatBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedMeasurementBuckets(live: List<BodyMeasurement>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.bodyMeasurements.first()
        prefs.applyMeasurementBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedCompositionBuckets(live: List<BodyCompositionEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.bodyCompositions.first()
        prefs.applyCompositionBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedFoodBuckets(live: List<FoodEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.foodEntries.first()
        prefs.applyFoodEntryBucketChanges(
            upsertsByMonth = live.groupBy { it.timestamp.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.timestamp.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedWaterBuckets(live: List<WaterEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.waterEntries.first()
        prefs.applyWaterBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedNoteBuckets(live: List<DailyNote>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.noteEntries.first()
        prefs.applyNoteBucketChanges(
            upsertsByMonth = live.groupBy { YearMonth.from(it.date) },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { YearMonth.from(it.date) },
            ),
        )
    }

    private suspend fun applyMergedNicotineBuckets(live: List<NicotineEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.nicotineEntries.first()
        prefs.applyNicotineBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    private suspend fun applyMergedCaffeineBuckets(live: List<CaffeineEntry>, localIds: Collection<String>) {
        val drop = uuidDropSet(localIds, live.map { it.id.toString() })
        val current = prefs.caffeineEntries.first()
        prefs.applyCaffeineBucketChanges(
            upsertsByMonth = live.groupBy { it.date.monthBucket() },
            removalIdsByMonth = removalsByMonth(
                current, drop, live, idOf = { it.id }, monthOf = { it.date.monthBucket() },
            ),
        )
    }

    /**
     * Single-blob stores (favorites, recipes) have no bucket API. Keep rows written
     * after the local snapshot, then overlay the merged live rows (live wins on id).
     */
    private fun <T> mergeBlobWithDropSet(
        current: List<T>,
        localIds: Collection<String>,
        live: List<T>,
        idOf: (T) -> UUID,
    ): List<T> {
        val localIdSet = localIds.toSet()
        val kept = current.filter { idOf(it).toString() !in localIdSet }
        return (live + kept).distinctBy { idOf(it) }
    }
}

private fun Instant.monthBucket(): YearMonth = YearMonth.from(atZone(ZoneId.systemDefault()))

private fun uuidDropSet(localIds: Collection<String>, mergedLiveIds: Collection<String>): Set<UUID> =
    SyncMerge.dropIdsNotInMerged(localIds, mergedLiveIds).mapNotNull {
        runCatching { UUID.fromString(it) }.getOrNull()
    }.toSet()

private fun <T> removalsByMonth(
    current: List<T>,
    dropIds: Set<UUID>,
    live: List<T>,
    idOf: (T) -> UUID,
    monthOf: (T) -> YearMonth,
): Map<YearMonth, Set<UUID>> {
    // A row whose date moved to another month on another device: the upsert
    // writes the new month only, so the copy in the old month must go.
    val liveMonths = live.associate { idOf(it) to monthOf(it) }
    return current.filter { row -> idOf(row) in dropIds || liveMonths[idOf(row)].let { it != null && it != monthOf(row) } }
        .groupBy(monthOf)
        .mapValues { (_, rows) -> rows.map(idOf).toSet() }
}

/**
 * The sync wire never carries `imageFilename` (local bytes only), and only
 * carries emoji since the #34 fix and photo refs since sync-1.4 (#122), so a
 * merged row is usually parsed without them. Keep the local visual fields (the
 * wire never overwrites one either; the emoji picker only sets, never removes)
 * so applying a merged document cannot drop food photos or emoji (#34). A wire
 * row carrying fresh photo refs wins over local ones (photo re-pick moved the
 * ref); a row without refs keeps the local refs (photo phase gated off).
 *
 * [wirePlanned] is null when an older version wrote the row; the local plan stays.
 * [wireHasBarcode] is false for the same reason; the local barcode stays.
 */
internal fun reattachLocalFields(
    entry: FoodEntry,
    local: Map<UUID, FoodEntry>,
    wirePlanned: Boolean? = null,
    wireHasBarcode: Boolean = false,
): FoodEntry {
    val localEntry = local[entry.id] ?: return entry
    return entry.copy(
        imageFilename = entry.imageFilename ?: localEntry.imageFilename,
        emoji = entry.emoji ?: localEntry.emoji,
        photoFilenames = entry.photoFilenames.ifEmpty { localEntry.photoFilenames },
        planned = wirePlanned ?: localEntry.planned,
        variantOf = localEntry.variantOf,
        photoOutdated = localEntry.photoOutdated,
        barcode = if (wireHasBarcode) entry.barcode else localEntry.barcode,
    )
}

/**
 * The recipe wire carries only macros, fiber, sugar and sodium per ingredient.
 * Keep this device's other nutrients, emoji and display amounts, or every sync
 * strips them. Fields that are on the wire always come from [recipe].
 */
internal fun reattachRecipeFields(recipe: Recipe, local: Map<UUID, Recipe>): Recipe {
    val localRecipe = local[recipe.id] ?: return recipe
    val localIngredients = localRecipe.ingredients.associateBy { it.id }
    return recipe.copy(
        emoji = localRecipe.emoji,
        servingsPerRecipe = localRecipe.servingsPerRecipe,
        ingredients = recipe.ingredients.map { wire ->
            localIngredients[wire.id]?.copy(
                name = wire.name,
                baseCalories = wire.baseCalories,
                baseProtein = wire.baseProtein,
                baseCarbs = wire.baseCarbs,
                baseFat = wire.baseFat,
                quantityScale = wire.quantityScale,
                baseFiber = wire.baseFiber,
                baseSugar = wire.baseSugar,
                baseSodium = wire.baseSodium,
            ) ?: wire
        },
    )
}

/** Last write wins on duplicate ids. */
internal fun wipeTombstones(rows: List<Pair<UUID, String>>, now: String): Map<String, SyncRevision> {
    val out = LinkedHashMap<String, SyncRevision>()
    for ((id, kind) in rows) {
        out[SyncDocument.revisionKey(id.toString(), kind)] = SyncRevision(updatedAt = now, deletedAt = now, kind = kind)
    }
    return out
}

/**
 * Moves favorites stored under a plain row id to their own key, see
 * [SyncDocument.revisionKey]. A live one also stands in for the diary row it
 * shared the id with, whose own revision it had overwritten.
 */
internal fun separateFavoriteRevisions(stored: Map<String, SyncRevision>): Map<String, SyncRevision> {
    val out = LinkedHashMap<String, SyncRevision>(stored.size)
    for ((key, revision) in stored) {
        val ownKey = SyncDocument.revisionKey(key.substringAfter(':'), revision.kind)
        if (ownKey == key) {
            out[key] = revision
            continue
        }
        if (ownKey !in stored) out[ownKey] = revision
        if (revision.deletedAt == null) out[key] = revision.copy(kind = "food")
    }
    return out
}
