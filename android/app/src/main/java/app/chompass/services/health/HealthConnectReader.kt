package app.chompass.services.health

import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.BodyWaterMassRecord
import androidx.health.connect.client.records.BoneMassRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.MealType as HCMealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import app.chompass.models.HourlyActiveHistory
import java.time.Duration
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

private const val TAG = "Chompass"

internal class HealthConnectReader(
    private val client: () -> HealthConnectClient?,
    private val granted: suspend () -> Set<String>,
    private val stepsRead: String,
    private val exerciseRead: String,
    private val sleepRead: String,
    private val restingHrRead: String,
    private val hydrationRead: String,
    private val hasEnergyRead: suspend () -> Boolean,
) {
    suspend fun readWeights(from: Instant, to: Instant): List<ExternalWeight> {
        val c = client() ?: return emptyList()
        val out = mutableListOf<ExternalWeight>()
        var pageToken: String? = null
        // readRecords returns one page (default 1000); follow pageToken so a large
        // history isn't silently truncated to the first page.
        do {
            val response = runCatching {
                c.readRecords(
                    ReadRecordsRequest(
                        recordType = WeightRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(from, to),
                        pageToken = pageToken
                    )
                )
            }.getOrNull() ?: break
            response.records.forEach {
                out.add(
                    ExternalWeight(
                        time = it.time,
                        weightKg = it.weight.inKilograms,
                        clientRecordId = it.metadata.clientRecordId,
                        recordId = it.metadata.id
                    )
                )
            }
            pageToken = response.pageToken
        } while (pageToken != null)
        return out
    }

    suspend fun readBodyFats(from: Instant, to: Instant): List<ExternalBodyFat> {
        val c = client() ?: return emptyList()
        val out = mutableListOf<ExternalBodyFat>()
        var pageToken: String? = null
        do {
            val response = runCatching {
                c.readRecords(
                    ReadRecordsRequest(
                        recordType = BodyFatRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(from, to),
                        pageToken = pageToken
                    )
                )
            }.getOrNull() ?: break
            response.records.forEach {
                out.add(
                    ExternalBodyFat(
                        time = it.time,
                        // Convert HC's 0–100 back to our 0–1 fraction convention.
                        bodyFatFraction = it.percentage.value / 100.0,
                        clientRecordId = it.metadata.clientRecordId,
                        recordId = it.metadata.id
                    )
                )
            }
            pageToken = response.pageToken
        } while (pageToken != null)
        return out
    }

    /**
     * Scale composition readings (bone mass, total body water, lean body mass) in the
     * range. Health Connect stores these as three separate record types written seconds
     * apart by the scale app, so the samples are CLUSTERED into one row per measurement
     * session: a gap of more than [COMPOSITION_CLUSTER_GAP] starts a new cluster, and
     * each cluster keeps its earliest time plus the first non-null value per field.
     *
     * Muscle mass and visceral-fat rating have no Health Connect record type, so they
     * stay null here (CSV import / sync / manual entry supply those).
     *
     * A per-type read failure (missing permission, binder error) skips that type only —
     * a user who granted lean mass but not bone mass still gets their lean mass.
     */
    suspend fun readBodyComposition(from: Instant, to: Instant): List<ExternalBodyComposition> {
        val c = client() ?: return emptyList()
        val samples = mutableListOf<CompositionSample>()

        suspend fun <T : androidx.health.connect.client.records.Record> collect(
            recordType: kotlin.reflect.KClass<T>,
            map: (T) -> CompositionSample,
        ) {
            var pageToken: String? = null
            do {
                val response = runCatching {
                    c.readRecords(
                        ReadRecordsRequest(
                            recordType = recordType,
                            timeRangeFilter = TimeRangeFilter.between(from, to),
                            pageToken = pageToken
                        )
                    )
                }.getOrNull() ?: break
                response.records.forEach { samples.add(map(it)) }
                pageToken = response.pageToken
            } while (pageToken != null)
        }

        collect(BoneMassRecord::class) {
            CompositionSample(
                time = it.time,
                boneMassKg = it.mass.inKilograms,
                clientRecordId = it.metadata.clientRecordId,
                recordId = it.metadata.id
            )
        }
        collect(BodyWaterMassRecord::class) {
            CompositionSample(
                time = it.time,
                totalBodyWaterKg = it.mass.inKilograms,
                clientRecordId = it.metadata.clientRecordId,
                recordId = it.metadata.id
            )
        }
        collect(LeanBodyMassRecord::class) {
            CompositionSample(
                time = it.time,
                leanMassKg = it.mass.inKilograms,
                clientRecordId = it.metadata.clientRecordId,
                recordId = it.metadata.id
            )
        }
        return clusterComposition(samples)
    }

    /** All NutritionRecords in the range, mapped back to Fud AI's units (the exact
     *  inverse of writeNutrition). Powers the food-log restore after a reinstall
     *  or new phone, where Health Connect data survives but app storage doesn't.
     *  Returns null when any page read fails (rate limit, binder error) so the
     *  caller can leave its one-shot flag unset and retry, instead of treating a
     *  partial read as the complete history. */
    suspend fun readNutrition(from: Instant, to: Instant): List<ExternalNutrition>? {
        val c = client() ?: return null
        val out = mutableListOf<ExternalNutrition>()
        var pageToken: String? = null
        do {
            val response = runCatching {
                c.readRecords(
                    ReadRecordsRequest(
                        recordType = NutritionRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(from, to),
                        pageToken = pageToken
                    )
                )
            }.getOrNull() ?: return null
            response.records.forEach {
                val cid = it.metadata.clientRecordId
                Log.i(TAG, "op=hc_nutrition phase=read source=restore clientId=${cid ?: "-"} own=${cid?.startsWith(HealthConnectManager.CLIENT_PREFIX) == true} time=${it.startTime.epochSecond} name=${it.name}")
                out.add(externalNutritionFrom(it))
            }
            pageToken = response.pageToken
        } while (pageToken != null)
        return out
    }

    /** All HydrationRecords in the range — the inverse of writeHydration. Powers
     *  the one-shot water-log restore after a reinstall/new phone. Returns null on
     *  any page failure (rate limit, binder error) so the caller can leave its
     *  one-shot flag unset and retry, mirroring readNutrition. */
    suspend fun readHydration(from: Instant, to: Instant): List<ExternalHydration>? {
        val c = client() ?: return null
        val out = mutableListOf<ExternalHydration>()
        var pageToken: String? = null
        do {
            val response = runCatching {
                c.readRecords(
                    ReadRecordsRequest(
                        recordType = HydrationRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(from, to),
                        pageToken = pageToken
                    )
                )
            }.getOrNull() ?: return null
            response.records.forEach {
                out.add(
                    ExternalHydration(
                        time = it.startTime,
                        milliliters = it.volume.inMilliliters.roundToInt(),
                        clientRecordId = it.metadata.clientRecordId,
                        recordId = it.metadata.id
                    )
                )
            }
            pageToken = response.pageToken
        } while (pageToken != null)
        return out
    }

    /** Active + total kilocalories for a single calendar day (today or past). */
    suspend fun readDailyEnergy(date: LocalDate): DailyEnergyBurn? {
        val c = client() ?: return null
        if (!hasEnergyRead()) return null
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val result = runCatching {
            c.aggregate(
                AggregateRequest(
                    metrics = setOf(
                        ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                        TotalCaloriesBurnedRecord.ENERGY_TOTAL
                    ),
                    timeRangeFilter = TimeRangeFilter.between(start, end)
                )
            )
        }.getOrNull() ?: return null
        val active = result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
        val total = result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.takeIf { it > 0.0 }
        if (active + (total ?: 0.0) <= 0.0) return null
        return DailyEnergyBurn(date = date, active = active, total = total)
    }

    /**
     * Active kcal for each clock hour of [date]. Index is the hour in
     * [ZoneId.systemDefault]. -1 means that hour was not in the response.
     * Null means the read failed; the caller leaves that date unchanged.
     * Today ends at now. A missing grouped-duration API falls back to at most
     * 24 hourly aggregates for this one day.
     */
    suspend fun readHourlyActive(date: LocalDate, now: Instant = Instant.now()): List<Int>? {
        val c = client() ?: return null
        if (!hasEnergyRead()) return null
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
        val end = if (date == LocalDate.now(zone)) minOf(now, dayEnd) else dayEnd
        if (!end.isAfter(start)) return null
        return try {
            placeHourlyBuckets(
                c.aggregateGroupByDuration(
                    AggregateGroupByDurationRequest(
                        metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                        timeRangeSlicer = Duration.ofHours(1),
                    ),
                ),
                date,
                zone,
            )
        } catch (e: NoClassDefFoundError) {
            readHourlyActiveFallback(c, date, zone, start, end)
        } catch (e: NoSuchMethodError) {
            readHourlyActiveFallback(c, date, zone, start, end)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Today, plus [days] days before it (default 28). Today is always read.
     * The last [HourlyActiveHistory.RECENT_REREAD_DAYS] are always read again,
     * so a zero written before the watch synced does not freeze. Older days
     * are skipped once every hour has a sample. A failed day is left unchanged.
     * A bucket with no energy metric stays missing (-1), not zero.
     */
    suspend fun readHourlyActiveBackfill(
        existing: Map<String, List<Int>>,
        days: Int = 28,
        today: LocalDate = LocalDate.now(),
    ): Map<String, List<Int>> {
        val merged = existing.toMutableMap()
        readHourlyActive(today)?.let { slots -> applyHourlyDay(merged, today, slots) }
        for (offset in 1..days) {
            val date = today.minusDays(offset.toLong())
            val key = date.toString()
            if (!HourlyActiveHistory.needsRefresh(merged[key], offset)) continue
            val slots = readHourlyActive(date) ?: continue
            applyHourlyDay(merged, date, slots)
        }
        return HourlyActiveHistory.sanitize(merged, today)
    }

    private fun applyHourlyDay(merged: MutableMap<String, List<Int>>, date: LocalDate, slots: List<Int>) {
        if (slots.size == HourlyActiveHistory.HOURS && slots.any { it >= 0 }) {
            merged[date.toString()] = slots
        } else {
            merged.remove(date.toString())
        }
    }

    private fun placeHourlyBuckets(
        buckets: List<androidx.health.connect.client.aggregate.AggregationResultGroupedByDuration>,
        date: LocalDate,
        zone: ZoneId,
    ): List<Int> {
        val slots = IntArray(HourlyActiveHistory.HOURS) { HourlyActiveHistory.MISSING }
        for (bucket in buckets) {
            val start = bucket.startTime.atZone(zone)
            if (start.toLocalDate() != date) continue
            val hour = start.hour
            if (hour !in 0..23) continue
            val energy = bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL] ?: continue
            slots[hour] = energy.inKilocalories.roundToInt().coerceAtLeast(0)
        }
        return slots.toList()
    }

    private suspend fun readHourlyActiveFallback(
        c: androidx.health.connect.client.HealthConnectClient,
        date: LocalDate,
        zone: ZoneId,
        start: Instant,
        end: Instant,
    ): List<Int> {
        val slots = IntArray(HourlyActiveHistory.HOURS) { HourlyActiveHistory.MISSING }
        for (hour in 0..23) {
            val hourStart = date.atStartOfDay(zone).plusHours(hour.toLong()).toInstant()
            val hourEnd = hourStart.plus(Duration.ofHours(1))
            if (!hourEnd.isAfter(start) || !hourStart.isBefore(end)) continue
            val from = maxOf(hourStart, start)
            val to = minOf(hourEnd, end)
            if (!to.isAfter(from)) continue
            val result = runCatching {
                c.aggregate(
                    AggregateRequest(
                        metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(from, to),
                    ),
                )
            }.getOrNull()
            if (result == null) continue
            val energy = result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL] ?: continue
            slots[hour] = energy.inKilocalories.roundToInt().coerceAtLeast(0)
        }
        return slots.toList()
    }

    suspend fun readRecentEnergySummary(days: Int = 14): HealthEnergySummary? {
        val c = client() ?: return null
        val requestedDays = maxOf(3, days)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val daily = mutableListOf<DailyEnergy>()

        for (offset in requestedDays downTo 1) {
            val date = today.minusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            val result = runCatching {
                c.aggregate(
                    AggregateRequest(
                        metrics = setOf(
                            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                            TotalCaloriesBurnedRecord.ENERGY_TOTAL
                        ),
                        timeRangeFilter = TimeRangeFilter.between(start, end)
                    )
                )
            }.getOrNull() ?: continue

            val active = result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
            val total = result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories?.takeIf { it > 0.0 }
            if (active + (total ?: 0.0) <= 0.0) continue
            daily.add(DailyEnergy(date = date, active = active, total = total))
        }

        if (daily.size < 3) return null

        val activeAverage = daily.sumOf { it.active } / daily.size
        val totalValues = daily.mapNotNull { it.total }
        val totalAverage = totalValues.takeIf { it.isNotEmpty() }?.let { values -> values.sum() / values.size }
        val basalAverage = totalAverage?.let { maxOf(0.0, it - activeAverage) }
        return HealthEnergySummary(
            activeAverageCalories = activeAverage.roundToInt(),
            basalAverageCalories = basalAverage?.roundToInt(),
            totalAverageCalories = totalAverage?.roundToInt(),
            daysUsed = daily.size,
            requestedDays = requestedDays,
            dailyActiveKcal = daily.mapNotNull { row ->
                val iso = row.date?.toString() ?: return@mapNotNull null
                iso to row.active.roundToInt().coerceAtLeast(0)
            }.filter { it.second > 0 }.toMap(),
        )
    }

    /**
     * Per-day steps + exercise minutes for the last [days] days, today included
     * (unlike the energy summary, partial "today" is exactly what an activity
     * card shows). Aggregates only the metrics whose read permission is granted;
     * days with no data are returned with zeros so the caller gets a full range.
     * Aggregated daily totals only — nothing is persisted (a per-record import
     * of high-frequency step data would bloat the DataStore JSON blobs).
     */
    suspend fun readDailyActivity(days: Int = 7): List<DailyActivity> {
        val c = client() ?: return emptyList()
        val g = granted()
        val metrics = buildSet {
            if (stepsRead in g) add(StepsRecord.COUNT_TOTAL)
            if (exerciseRead in g) add(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
        }
        if (metrics.isEmpty()) return emptyList()

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val out = mutableListOf<DailyActivity>()
        for (offset in (maxOf(1, days) - 1) downTo 0) {
            val date = today.minusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            val result = runCatching {
                c.aggregate(
                    AggregateRequest(
                        metrics = metrics,
                        timeRangeFilter = TimeRangeFilter.between(start, end)
                    )
                )
            }.getOrNull()
            out.add(
                DailyActivity(
                    date = date,
                    steps = result?.get(StepsRecord.COUNT_TOTAL) ?: 0L,
                    exerciseMinutes = result?.get(ExerciseSessionRecord.EXERCISE_DURATION_TOTAL)
                        ?.toMinutes()?.toInt() ?: 0
                )
            )
        }
        return out
    }

    /**
     * Per-day sleep minutes, resting heart rate and hydration for the last [days]
     * days, today included — the display counterpart to [readDailyActivity].
     * Aggregates only the metrics whose read permission is granted; a day with no
     * data for a metric returns null for it. Nothing is persisted.
     */
    suspend fun readDailyWellness(days: Int = 7): List<DailyWellness> {
        val c = client() ?: return emptyList()
        val g = granted()
        val wantSleep = sleepRead in g
        val wantHr = restingHrRead in g
        val wantHydration = hydrationRead in g
        val metrics = buildSet {
            if (wantSleep) add(SleepSessionRecord.SLEEP_DURATION_TOTAL)
            if (wantHr) add(RestingHeartRateRecord.BPM_AVG)
            if (wantHydration) add(HydrationRecord.VOLUME_TOTAL)
        }
        if (metrics.isEmpty()) return emptyList()

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val out = mutableListOf<DailyWellness>()
        for (offset in (maxOf(1, days) - 1) downTo 0) {
            val date = today.minusDays(offset.toLong())
            val start = date.atStartOfDay(zone).toInstant()
            val end = date.plusDays(1).atStartOfDay(zone).toInstant()
            val result = runCatching {
                c.aggregate(
                    AggregateRequest(
                        metrics = metrics,
                        timeRangeFilter = TimeRangeFilter.between(start, end)
                    )
                )
            }.getOrNull()
            val sleepMinutes = result?.get(SleepSessionRecord.SLEEP_DURATION_TOTAL)?.toMinutes()?.toInt()
            val restingHr = result?.get(RestingHeartRateRecord.BPM_AVG)
            val hydrationMl = result?.get(HydrationRecord.VOLUME_TOTAL)?.inMilliliters
            out.add(
                DailyWellness(
                    date = date,
                    sleepMinutes = sleepMinutes?.takeIf { it > 0 },
                    restingHeartRateBpm = restingHr?.takeIf { it > 0 },
                    hydrationMl = hydrationMl?.takeIf { it > 0 }
                )
            )
        }
        return out
    }

    /** Opaque token used to fetch incremental changes. Call once, persist, pass back later.
     *  Now watches both Weight and BodyFat records — a single token reflects upserts of either. */
    suspend fun getChangesToken(
        recordTypes: Set<kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>> =
            setOf(WeightRecord::class, BodyFatRecord::class)
    ): String? {
        val c = client() ?: return null
        if (recordTypes.isEmpty()) return null
        return runCatching {
            c.getChangesToken(
                androidx.health.connect.client.request.ChangesTokenRequest(recordTypes = recordTypes)
            )
        }.getOrNull()
    }

    /** Returns observed external weight upserts since [sinceToken] plus the next token to use.
     *  Returns null when the token is expired or invalid so the caller re-backfills from scratch
     *  (an expired token is a *successful* response with changesTokenExpired=true, not an exception). */
    suspend fun consumeWeightChanges(sinceToken: String): Pair<List<ExternalWeight>, String?>? {
        val c = client() ?: return null
        val results = mutableListOf<ExternalWeight>()
        var token = sinceToken
        // getChanges returns one page; drain hasMore so we don't truncate a large backlog.
        while (true) {
            val changes = runCatching { c.getChanges(token) }.getOrNull() ?: return null
            if (changes.changesTokenExpired) return null
            changes.changes.filterIsInstance<UpsertionChange>().forEach { change ->
                val rec = change.record as? WeightRecord ?: return@forEach
                // Skip samples we wrote ourselves (prefix matches our tag).
                val cid = rec.metadata.clientRecordId
                if (cid != null && cid.startsWith(HealthConnectManager.CLIENT_PREFIX)) return@forEach
                results.add(
                    ExternalWeight(
                        time = rec.time,
                        weightKg = rec.weight.inKilograms,
                        clientRecordId = cid,
                        recordId = rec.metadata.id
                    )
                )
            }
            token = changes.nextChangesToken
            if (!changes.hasMore) break
        }
        return results to token
    }

    /** Sibling of [consumeWeightChanges] for BodyFat records. The combined
     *  changes-token watches both record types, so callers should drain both
     *  consumers using the SAME nextChangesToken returned by either call.
     *  We expose them as separate functions only to keep each result strongly typed. */
    suspend fun consumeBodyFatChanges(sinceToken: String): Pair<List<ExternalBodyFat>, String?>? {
        val c = client() ?: return null
        val results = mutableListOf<ExternalBodyFat>()
        var token = sinceToken
        while (true) {
            val changes = runCatching { c.getChanges(token) }.getOrNull() ?: return null
            if (changes.changesTokenExpired) return null
            changes.changes.filterIsInstance<UpsertionChange>().forEach { change ->
                val rec = change.record as? BodyFatRecord ?: return@forEach
                val cid = rec.metadata.clientRecordId
                if (cid != null && cid.startsWith(HealthConnectManager.CLIENT_PREFIX)) return@forEach
                results.add(
                    ExternalBodyFat(
                        time = rec.time,
                        bodyFatFraction = rec.percentage.value / 100.0,
                        clientRecordId = cid,
                        recordId = rec.metadata.id
                    )
                )
            }
            token = changes.nextChangesToken
            if (!changes.hasMore) break
        }
        return results to token
    }

    /** Sibling of [consumeWeightChanges] for NutritionRecords — powers the live
     *  import of meals other apps log to Health Connect. Own records (fudai_ tag)
     *  are skipped here so app-written meals don't echo back in. */
    suspend fun consumeNutritionChanges(sinceToken: String): Pair<List<ExternalNutrition>, String?>? {
        val c = client() ?: return null
        val results = mutableListOf<ExternalNutrition>()
        var token = sinceToken
        while (true) {
            val changes = runCatching { c.getChanges(token) }.getOrNull() ?: return null
            if (changes.changesTokenExpired) return null
            changes.changes.filterIsInstance<UpsertionChange>().forEach { change ->
                val rec = change.record as? NutritionRecord ?: return@forEach
                val cid = rec.metadata.clientRecordId
                val own = cid != null && cid.startsWith(HealthConnectManager.CLIENT_PREFIX)
                Log.i(TAG, "op=hc_nutrition phase=read source=changes clientId=${cid ?: "-"} own=$own time=${rec.startTime.epochSecond} name=${rec.name}")
                if (own) return@forEach
                results.add(externalNutritionFrom(rec))
            }
            token = changes.nextChangesToken
            if (!changes.hasMore) break
        }
        return results to token
    }

    /** Sibling of [consumeWeightChanges] for the three composition record types. The
     *  combined changes-token watches every seeded type, so callers drain the typed
     *  consumers using the SAME nextChangesToken. Samples are clustered exactly like
     *  [readBodyComposition], so a scale session arrives as one row. */
    suspend fun consumeCompositionChanges(sinceToken: String): Pair<List<ExternalBodyComposition>, String?>? {
        val c = client() ?: return null
        val samples = mutableListOf<CompositionSample>()
        var token = sinceToken
        while (true) {
            val changes = runCatching { c.getChanges(token) }.getOrNull() ?: return null
            if (changes.changesTokenExpired) return null
            changes.changes.filterIsInstance<UpsertionChange>().forEach { change ->
                val rec = change.record
                val cid = when (rec) {
                    is BoneMassRecord -> rec.metadata.clientRecordId
                    is BodyWaterMassRecord -> rec.metadata.clientRecordId
                    is LeanBodyMassRecord -> rec.metadata.clientRecordId
                    else -> null
                }
                // We never write composition records, so an own-tagged one can only
                // be a leftover from another install: skip it like the other consumers.
                if (cid != null && cid.startsWith(HealthConnectManager.CLIENT_PREFIX)) return@forEach
                when (rec) {
                    is BoneMassRecord -> samples.add(
                        CompositionSample(
                            time = rec.time,
                            boneMassKg = rec.mass.inKilograms,
                            clientRecordId = cid,
                            recordId = rec.metadata.id
                        )
                    )
                    is BodyWaterMassRecord -> samples.add(
                        CompositionSample(
                            time = rec.time,
                            totalBodyWaterKg = rec.mass.inKilograms,
                            clientRecordId = cid,
                            recordId = rec.metadata.id
                        )
                    )
                    is LeanBodyMassRecord -> samples.add(
                        CompositionSample(
                            time = rec.time,
                            leanMassKg = rec.mass.inKilograms,
                            clientRecordId = cid,
                            recordId = rec.metadata.id
                        )
                    )
                }
            }
            token = changes.nextChangesToken
            if (!changes.hasMore) break
        }
        return clusterComposition(samples) to token
    }

    /** One raw InstantaneousRecord of a composition type, before session clustering. */
    private data class CompositionSample(
        val time: Instant,
        val boneMassKg: Double? = null,
        val totalBodyWaterKg: Double? = null,
        val leanMassKg: Double? = null,
        val clientRecordId: String? = null,
        val recordId: String = ""
    )

    /**
     * Group samples written within [COMPOSITION_CLUSTER_GAP] of each other into one
     * reading: earliest timestamp, first non-null value per field. A scale emits bone
     * mass, body water and lean mass as separate records seconds apart, so exact
     * timestamps never match — a 10-minute session window does.
     */
    private fun clusterComposition(samples: List<CompositionSample>): List<ExternalBodyComposition> {
        if (samples.isEmpty()) return emptyList()
        val out = mutableListOf<ExternalBodyComposition>()
        var cluster = mutableListOf<CompositionSample>()
        fun flush() {
            if (cluster.isEmpty()) return
            out.add(
                ExternalBodyComposition(
                    time = cluster.first().time,
                    boneMassKg = cluster.firstNotNullOfOrNull { it.boneMassKg },
                    totalBodyWaterKg = cluster.firstNotNullOfOrNull { it.totalBodyWaterKg },
                    muscleMassKg = null,
                    leanMassKg = cluster.firstNotNullOfOrNull { it.leanMassKg },
                    visceralFatRating = null,
                    clientRecordId = cluster.firstNotNullOfOrNull { it.clientRecordId },
                    recordId = cluster.firstNotNullOfOrNull { it.recordId }.orEmpty()
                )
            )
            cluster = mutableListOf()
        }
        for (sample in samples.sortedBy { it.time }) {
            if (cluster.isNotEmpty() &&
                java.time.Duration.between(cluster.last().time, sample.time) > COMPOSITION_CLUSTER_GAP
            ) {
                flush()
            }
            cluster.add(sample)
        }
        flush()
        return out
    }

    private fun externalNutritionFrom(it: NutritionRecord): ExternalNutrition = ExternalNutrition(
        time = it.startTime,
        name = it.name,
        mealType = mealTypeFrom(it.mealType),
        calories = it.energy?.inKilocalories,
        protein = it.protein?.inGrams,
        carbs = it.totalCarbohydrate?.inGrams,
        fat = it.totalFat?.inGrams,
        fiber = it.dietaryFiber?.inGrams,
        sugar = it.sugar?.inGrams,
        saturatedFat = it.saturatedFat?.inGrams,
        monounsaturatedFat = it.monounsaturatedFat?.inGrams,
        polyunsaturatedFat = it.polyunsaturatedFat?.inGrams,
        transFat = it.transFat?.inGrams,
        cholesterol = it.cholesterol?.inMilligrams,
        sodium = it.sodium?.inMilligrams,
        potassium = it.potassium?.inMilligrams,
        calcium = it.calcium?.inMilligrams,
        iron = it.iron?.inMilligrams,
        magnesium = it.magnesium?.inMilligrams,
        zinc = it.zinc?.inMilligrams,
        vitaminA = it.vitaminA?.inMicrograms,
        vitaminC = it.vitaminC?.inMilligrams,
        vitaminD = it.vitaminD?.inMicrograms,
        vitaminB12 = it.vitaminB12?.inMicrograms,
        vitaminE = it.vitaminE?.inMilligrams,
        vitaminK = it.vitaminK?.inMicrograms,
        folate = it.folate?.inMicrograms,
        clientRecordId = it.metadata.clientRecordId,
        recordId = it.metadata.id
    )

    private fun mealTypeFrom(hcMealType: Int): app.chompass.models.MealType = when (hcMealType) {
        HCMealType.MEAL_TYPE_BREAKFAST -> app.chompass.models.MealType.BREAKFAST
        HCMealType.MEAL_TYPE_LUNCH -> app.chompass.models.MealType.LUNCH
        HCMealType.MEAL_TYPE_DINNER -> app.chompass.models.MealType.DINNER
        HCMealType.MEAL_TYPE_SNACK -> app.chompass.models.MealType.SNACK
        else -> app.chompass.models.MealType.OTHER
    }

    private companion object {
        /** Composition records landing within this gap belong to one scale session. */
        val COMPOSITION_CLUSTER_GAP: java.time.Duration = java.time.Duration.ofMinutes(10)
    }
}
