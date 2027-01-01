package com.example.workoutbuddy.steps

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock

/** The phone's own sensor, for counting as the user moves. */
interface LiveSteps {
    /** Whether the phone has one. */
    val isAvailable: Boolean
    val isAllowed: Boolean

    /**
     * Starts listening, or asks for the latest number when already listening. [onTotal] gets a
     * time and the steps since the phone was started, which also covers steps taken while the app
     * heard nothing because the screen was off.
     */
    fun listen(onTotal: (time: Long, total: Long) -> Unit)
    fun stop()
}

class SensorLiveSteps(private val context: Context) : LiveSteps {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private var listener: SensorEventListener? = null

    override val isAvailable: Boolean get() = sensor != null
    override val isAllowed: Boolean get() = PhoneCounterSteps.isAllowed(context)

    override fun listen(onTotal: (time: Long, total: Long) -> Unit) {
        stop()
        val counter = sensor ?: return
        val new = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Sensors use the time since the phone was started.
                val age = SystemClock.elapsedRealtime() - event.timestamp / 1_000_000
                onTotal(System.currentTimeMillis() - age.coerceAtLeast(0), event.values[0].toLong())
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        listener = new
        manager?.registerListener(new, counter, SensorManager.SENSOR_DELAY_UI)
    }

    override fun stop() {
        listener?.let { manager?.unregisterListener(it) }
        listener = null
    }
}

/**
 * Step totals as they came in since [startedAt]. With the screen off they come late and in
 * jumps, so steps between two of them are spread evenly over the time in between.
 */
class StepTrack(private val startedAt: Long) {
    private val samples = mutableListOf<Pair<Long, Long>>()

    fun add(time: Long, total: Long) {
        // The first number can date from a step taken long before.
        val at = maxOf(time, startedAt)
        val last = samples.lastOrNull()
        if (last != null && (total < last.second || at < last.first)) return
        if (last != null && at == last.first) samples.removeAt(samples.lastIndex)
        samples += at to total
    }

    /** Drops what is no longer needed to tell the steps since [time]. */
    fun forgetBefore(time: Long) {
        while (samples.size > 1 && samples[1].first <= time) samples.removeAt(0)
    }

    /** Null until the first number came in. */
    fun between(from: Long, to: Long): Int? = if (samples.isEmpty()) null else (totalAt(to) - totalAt(from)).toInt().coerceAtLeast(0)

    private fun totalAt(time: Long): Long {
        val next = samples.indexOfFirst { it.first >= time }
        if (next == -1) return samples.last().second
        if (next == 0) return samples.first().second
        val (t0, n0) = samples[next - 1]
        val (t1, n1) = samples[next]
        return n0 + (n1 - n0) * (time - t0) / (t1 - t0)
    }
}
