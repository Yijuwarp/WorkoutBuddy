package com.example.workoutbuddy.steps

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/** A place steps can be read from. */
interface StepSource {
    suspend fun isAllowed(): Boolean

    /** Steps by day. Days nothing is known about are left out. */
    suspend fun read(days: LongRange): Map<Long, Int>

    /** Steps in each of these times, in epoch ms. */
    suspend fun readDuring(times: List<LongRange>): List<Int>

    /** Called once steps are turned on, and again on each read, so it must be cheap to repeat. */
    suspend fun start() {}
    suspend fun stop() {}
}

enum class HealthConnectStatus {
    READY,
    /** Installed, but too old to use. */
    OUTDATED,
    /** Android 9 to 13 without it. It can be installed from the Play Store. */
    NOT_INSTALLED,
    /** Android too old for it, or a phone that doesn't have it. */
    UNAVAILABLE
}

/** What this phone can do. */
data class StepDevice(
    val healthConnect: HealthConnectStatus,
    /** Whether Health Connect counts the phone's own steps, or only holds what other apps put there. */
    val healthConnectCounts: Boolean,
    val phoneCounter: Boolean
)

enum class StepSourceId { HEALTH_CONNECT, PHONE }

/** Where steps come from on this phone, in the order their permissions are asked for. */
fun sourcesFor(device: StepDevice): List<StepSourceId> = buildList {
    val healthConnect = device.healthConnect == HealthConnectStatus.READY
    if (healthConnect) add(StepSourceId.HEALTH_CONNECT)
    if (device.phoneCounter && !(healthConnect && device.healthConnectCounts)) add(StepSourceId.PHONE)
}

/** Reads steps from every source this phone has and the user allowed. */
class StepSources(private val findDevice: () -> StepDevice, private val sources: Map<StepSourceId, StepSource>) {

    val device: StepDevice get() = findDevice()

    private fun available() = sourcesFor(device).mapNotNull { id -> sources[id]?.let { id to it } }

    // An outdated Health Connect only needs an update.
    val isSupported: Boolean get() = available().isNotEmpty() || device.healthConnect == HealthConnectStatus.OUTDATED

    suspend fun allowed(): List<StepSourceId> = available().filter { (_, source) -> orNull { source.isAllowed() } == true }.map { it.first }

    /** What still has to be asked for, in order. */
    suspend fun missing(): List<StepSourceId> = available().map { it.first } - allowed().toSet()

    /**
     * Steps by day, or null when nothing could be read. Both sources can hold the same steps, so a
     * day takes the higher of the two and never their sum.
     */
    suspend fun read(days: LongRange): Map<Long, Int>? = fromEach { it.read(days) }
        ?.flatMap { it.entries }?.groupBy({ it.key }, { it.value })?.mapValues { it.value.max() }

    /** Steps in each of these times, or null when nothing could be read. */
    suspend fun readDuring(times: List<LongRange>): List<Int>? {
        if (times.isEmpty()) return emptyList()
        return fromEach { it.readDuring(times) }?.reduce { a, b -> a.zip(b, ::maxOf) }
    }

    private suspend fun <T> fromEach(read: suspend (StepSource) -> T): List<T>? = coroutineScope {
        allowed().map { id ->
            val source = sources.getValue(id)
            async { orNull { source.start(); read(source) } }
        }.awaitAll().filterNotNull().ifEmpty { null }
    }

    suspend fun stop() = sources.values.forEach { orNull { it.stop() } }

    // These are other apps on the phone. Whatever goes wrong there must not break this one.
    private suspend fun <T> orNull(block: suspend () -> T): T? = try {
        withTimeoutOrNull(TIMEOUT_MS) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val TIMEOUT_MS = 2_000L
    }
}
