package com.example.workoutbuddy.steps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.fitness.FitnessLocal
import com.google.android.gms.fitness.LocalRecordingClient
import com.google.android.gms.fitness.data.LocalDataType
import com.google.android.gms.fitness.data.LocalField
import com.google.android.gms.fitness.request.LocalDataReadRequest
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.util.concurrent.TimeUnit

/**
 * The phone's own step counter, kept by Google Play services without an account. It counts from
 * when it is started and keeps about ten days.
 */
class PhoneCounterSteps(private val context: Context) : StepSource {

    private val client by lazy { FitnessLocal.getLocalRecordingClient(context) }

    override suspend fun isAllowed(): Boolean = isAllowed(context)

    @SuppressLint("MissingPermission") // only started once allowed
    override suspend fun start() {
        client.subscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).result()
    }

    @SuppressLint("MissingPermission")
    override suspend fun stop() {
        client.unsubscribe(LocalDataType.TYPE_STEP_COUNT_DELTA).result()
    }

    override suspend fun read(days: LongRange): Map<Long, Int> {
        val now = System.currentTimeMillis()
        val first = maxOf(days.first, StepCalendar.dayOf(now) - DAYS_KEPT)
        val end = minOf(StepCalendar.startOf(days.last + 1), now)
        // By the hour from midnight, then added up, because a day can be 23 or 25 hours long.
        return readBuckets(StepCalendar.startOf(first), end, 1, TimeUnit.HOURS)
            .groupBy({ StepCalendar.dayOf(it.first) }, { it.second }).mapValues { it.value.sum() }
    }

    override suspend fun readDuring(times: List<LongRange>): List<Int> = times.map { time ->
        val length = (time.last - time.first).coerceAtLeast(1)
        readBuckets(time.first, time.first + length, length.toInt(), TimeUnit.MILLISECONDS).sumOf { it.second }
    }

    /** When each part with steps started, and how many it had. */
    private suspend fun readBuckets(from: Long, to: Long, length: Int, unit: TimeUnit): List<Pair<Long, Int>> {
        val request = LocalDataReadRequest.Builder()
            .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .bucketByTime(length, unit)
            .setTimeRange(from, to, TimeUnit.MILLISECONDS)
            .build()
        return client.readData(request).result().buckets.mapNotNull { bucket ->
            val points = bucket.dataSets.flatMap { it.dataPoints }
            if (points.isEmpty()) null
            else bucket.getStartTime(TimeUnit.MILLISECONDS) to points.sumOf { it.getValue(LocalField.FIELD_STEPS).asInt() }
        }
    }

    private suspend fun <T> Task<T>.result(): T = runInterruptible(Dispatchers.IO) { Tasks.await(this) }

    companion object {
        private const val DAYS_KEPT = 9L

        /** Android 9 and older don't ask for this permission. */
        fun isAllowed(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

        fun isSupported(context: Context): Boolean =
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER) &&
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(
                    context, LocalRecordingClient.LOCAL_RECORDING_CLIENT_MIN_VERSION_CODE
                ) == ConnectionResult.SUCCESS
    }
}

/** The step sources of this phone. */
fun stepSources(context: Context): StepSources {
    fun device() = StepDevice(HealthConnectSteps.status(context), HealthConnectSteps.countsPhoneSteps(), PhoneCounterSteps.isSupported(context))
    return StepSources(::device, buildMap {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) put(StepSourceId.HEALTH_CONNECT, HealthConnectSteps(context))
        put(StepSourceId.PHONE, PhoneCounterSteps(context))
    })
}
