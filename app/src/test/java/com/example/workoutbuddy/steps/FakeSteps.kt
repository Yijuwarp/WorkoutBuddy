package com.example.workoutbuddy.steps

import kotlinx.coroutines.delay

class FakeSource(
    var allowed: Boolean = true,
    val counts: MutableMap<Long, Int> = mutableMapOf(),
    var fails: Boolean = false,
    var hangs: Boolean = false
) : StepSource {
    var lastRead: LongRange? = null
    var stopped = false
    override suspend fun isAllowed() = allowed
    override suspend fun read(days: LongRange): Map<Long, Int> {
        lastRead = days
        if (hangs) delay(60_000)
        if (fails) throw IllegalStateException("not now")
        return counts.filterKeys { it in days }
    }
    /** Steps counted in any time asked about, in the order they are asked. */
    var during: (LongRange) -> Int = { 0 }
    override suspend fun readDuring(times: List<LongRange>): List<Int> {
        if (fails) throw IllegalStateException("not now")
        return times.map(during)
    }
    override suspend fun stop() { stopped = true }
}

fun fakeSources(
    healthConnect: FakeSource = FakeSource(),
    phone: FakeSource = FakeSource(),
    device: StepDevice = StepDevice(HealthConnectStatus.READY, healthConnectCounts = true, phoneCounter = true)
) = StepSources({ device }, mapOf(StepSourceId.HEALTH_CONNECT to healthConnect, StepSourceId.PHONE to phone))

/** A sensor that counts when told to. */
class FakeLiveSteps(override val isAvailable: Boolean = true, override var isAllowed: Boolean = true) : LiveSteps {
    private var onTotal: ((Long, Long) -> Unit)? = null
    var total = 50_000L
    val isListening get() = onTotal != null
    override fun listen(onTotal: (time: Long, total: Long) -> Unit) {
        this.onTotal = onTotal
        onTotal(0, total)
    }
    override fun stop() { onTotal = null }
    fun walk(steps: Int, time: Long = System.currentTimeMillis()) {
        total += steps
        onTotal?.invoke(time, total)
    }
}
