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
    override suspend fun stop() { stopped = true }
}

fun fakeSources(
    healthConnect: FakeSource = FakeSource(),
    phone: FakeSource = FakeSource(),
    device: StepDevice = StepDevice(HealthConnectStatus.READY, healthConnectCounts = true, phoneCounter = true)
) = StepSources({ device }, mapOf(StepSourceId.HEALTH_CONNECT to healthConnect, StepSourceId.PHONE to phone))
