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
        val request = LocalDataReadRequest.Builder()
            .aggregate(LocalDataType.TYPE_STEP_COUNT_DELTA)
            .bucketByTime(1, TimeUnit.HOURS)
            .setTimeRange(StepCalendar.startOf(first), end, TimeUnit.MILLISECONDS)
            .build()
        return client.readData(request).result().buckets.mapNotNull { bucket ->
            val points = bucket.dataSets.flatMap { it.dataPoints }
            if (points.isEmpty()) null
            else StepCalendar.dayOf(bucket.getStartTime(TimeUnit.MILLISECONDS)) to points.sumOf { it.getValue(LocalField.FIELD_STEPS).asInt() }
        }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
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
