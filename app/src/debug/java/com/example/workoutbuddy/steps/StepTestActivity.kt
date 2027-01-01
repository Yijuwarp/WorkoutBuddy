package com.example.workoutbuddy.steps

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.workoutbuddy.theme.Warm
import com.example.workoutbuddy.theme.WorkoutBuddyTheme
import com.example.workoutbuddy.ui.components.PrimaryButton
import com.example.workoutbuddy.ui.components.ScreenTitle
import com.example.workoutbuddy.ui.components.SecondaryButton
import com.example.workoutbuddy.ui.components.SystemBarIcons
import com.example.workoutbuddy.ui.components.WarmCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

// Answers what the documentation doesn't: how late steps arrive, whether several apps double them,
// and whether a walk keeps counting with the screen off.

private fun clock(time: Long) = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date(time))

/** A walk being timed. [first] and [last] are the phone's running step total since it was started. */
private data class TestWalk(
    val startedAt: Long,
    val endedAt: Long? = null,
    val first: Long? = null,
    val last: Long? = null,
    val lastEventAt: Long? = null,
    val eventsOnScreen: Int = 0,
    val eventsOffScreen: Int = 0
) {
    val steps: Long? get() = if (first != null && last != null) last - first else null
}

/** Outlives the screen, as a timer in the app would. Saved, so a restart of the app shows up too. */
private object LiveCounter : SensorEventListener {
    val walk = MutableStateFlow<TestWalk?>(null)
    var isOnScreen = false

    fun start(context: Context) {
        walk.value = TestWalk(System.currentTimeMillis())
        register(context)
        save(context)
    }

    fun stop(context: Context) {
        context.getSystemService(SensorManager::class.java).unregisterListener(this)
        walk.update { it?.copy(endedAt = System.currentTimeMillis()) }
        save(context)
    }

    fun register(context: Context) {
        val manager = context.getSystemService(SensorManager::class.java)
        manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun save(context: Context) {
        val w = walk.value ?: return
        context.getSharedPreferences("step_test", Context.MODE_PRIVATE).edit {
            putLong("start", w.startedAt); putLong("end", w.endedAt ?: 0); putLong("first", w.first ?: -1); putLong("last", w.last ?: -1)
        }
    }

    /** True when the walk had to be restored because Android closed the app. */
    fun restore(context: Context): Boolean {
        if (walk.value != null) return false
        val saved = context.getSharedPreferences("step_test", Context.MODE_PRIVATE)
        val start = saved.getLong("start", 0).takeIf { it > 0 } ?: return false
        walk.value = TestWalk(
            start, saved.getLong("end", 0).takeIf { it > 0 }, saved.getLong("first", -1).takeIf { it >= 0 }, saved.getLong("last", -1).takeIf { it >= 0 }
        )
        if (walk.value?.endedAt == null) register(context)
        return true
    }

    override fun onSensorChanged(event: SensorEvent) {
        val total = event.values[0].toLong()
        walk.update {
            it?.copy(
                first = it.first ?: total, last = total, lastEventAt = System.currentTimeMillis(),
                eventsOnScreen = it.eventsOnScreen + if (isOnScreen) 1 else 0,
                eventsOffScreen = it.eventsOffScreen + if (isOnScreen) 0 else 1
            )
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@RequiresApi(Build.VERSION_CODES.P)
private class Probe(private val context: Context) {
    private val client = HealthConnectClient.getOrCreate(context)
    private val phone = PhoneCounterSteps(context)

    private suspend fun total(from: Long, to: Long): Long =
        client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(Instant.ofEpochMilli(from), Instant.ofEpochMilli(to))))[StepsRecord.COUNT_TOTAL] ?: 0

    private suspend fun line(name: String, block: suspend () -> String): String =
        try { "$name: ${block()}" } catch (e: CancellationException) { throw e } catch (e: Exception) { "$name: failed (${e.javaClass.simpleName}: ${e.message})" }

    suspend fun today(now: Long): List<String> {
        val day = StepCalendar.dayOf(now)
        val start = StepCalendar.startOf(day)
        return listOf(
            line("Health Connect, all together") { "${total(start, now)}" },
            line("By app") {
                val records = buildList {
                    var page: String? = null
                    do {
                        val response = client.readRecords(
                            ReadRecordsRequest(StepsRecord::class, TimeRangeFilter.between(Instant.ofEpochMilli(start), Instant.ofEpochMilli(now)), pageToken = page)
                        )
                        addAll(response.records)
                        page = response.pageToken
                    } while (page != null)
                }
                if (records.isEmpty()) "nothing" else records.groupBy { it.metadata.dataOrigin.packageName }.entries.joinToString("") { (app, list) ->
                    val longest = list.maxOf { it.endTime.epochSecond - it.startTime.epochSecond } / 60
                    val age = (now - list.maxOf { it.endTime.toEpochMilli() }) / 1000
                    "\n   $app: ${list.sumOf { it.count }} in ${list.size} entries, longest $longest min, newest $age s ago"
                }
            },
            line("Phone counter") { phone.start(); "${phone.read(day..day)[day] ?: 0}" }
        )
    }

    suspend fun walk(walk: TestWalk, now: Long): String = line("Health Connect for the same time") { "${total(walk.startedAt, walk.endedAt ?: now)}" }
}

class StepTestActivity : ComponentActivity() {

    private val log by lazy { File(filesDir, "step-test.txt") }

    private fun note(text: String) = log.appendText("${SimpleDateFormat("MM-dd HH:mm:ss", Locale.ROOT).format(Date())} $text\n")

    override fun onStart() {
        super.onStart()
        LiveCounter.walk.value?.let { if (it.endedAt == null) note("Screen on. Live so far: ${it.steps}, updates while off: ${it.eventsOffScreen}") }
        LiveCounter.isOnScreen = true
    }

    override fun onStop() {
        super.onStop()
        LiveCounter.isOnScreen = false
        LiveCounter.save(this)
        LiveCounter.walk.value?.let { if (it.endedAt == null) note("Screen off. Live so far: ${it.steps}") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || HealthConnectSteps.status(this) != HealthConnectStatus.READY) {
            setContent { WorkoutBuddyTheme { Text("This test needs Health Connect.", Modifier.safeDrawingPadding()) } }
            return
        }
        if (LiveCounter.restore(this) && LiveCounter.walk.value?.endedAt == null) note("Android closed the app during the walk")
        val probe = Probe(this)
        setContent { WorkoutBuddyTheme { TestScreen(probe) } }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    @androidx.compose.runtime.Composable
    private fun TestScreen(probe: Probe) {
        val walk by LiveCounter.walk.collectAsState()
        var today by remember { mutableStateOf(listOf("Reading…")) }
        var walkLine by remember { mutableStateOf("") }
        var readAt by remember { mutableStateOf("") }
        var retry by remember { mutableIntStateOf(0) }
        var copied by remember { mutableStateOf(false) }

        val askMotion = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { retry++ }
        val askHealth = rememberLauncherForActivityResult(AskHealthConnect()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) askMotion.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            retry++
        }

        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(retry) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    val now = System.currentTimeMillis()
                    today = probe.today(now)
                    val current = LiveCounter.walk.value
                    walkLine = current?.let { probe.walk(it, now) }.orEmpty()
                    readAt = clock(now)
                    note(today.joinToString("; ").replace("\n   ", " | ") + (current?.let { "; walk ${clock(it.startedAt)}–${it.endedAt?.let(::clock) ?: "now"} live ${it.steps}, $walkLine" } ?: ""))
                    delay(15_000)
                }
            }
        }

        SystemBarIcons()
        Surface(Modifier.fillMaxSize(), color = Warm.colors.page, contentColor = Warm.colors.ink) {
            Column(
                Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScreenTitle("Step test")
                SecondaryButton("1. Allow steps and physical activity", { askHealth.launch(Unit) }, Modifier.fillMaxWidth())
                WarmCard {
                    Text("Today, read at $readAt", style = MaterialTheme.typography.titleMedium)
                    today.forEach { Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium) }
                }
                WarmCard {
                    Text("Walk", style = MaterialTheme.typography.titleMedium)
                    val current = walk
                    if (current == null) Text("Press start, turn the screen off, and walk for about 10 minutes with the phone in your pocket.", style = MaterialTheme.typography.bodyMedium)
                    else {
                        Text("${clock(current.startedAt)} to ${current.endedAt?.let(::clock) ?: "now"}", style = MaterialTheme.typography.bodyMedium)
                        Text("Live: ${current.steps ?: "waiting for the first step"}", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleLarge)
                        Text(walkLine, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Live updates: ${current.eventsOnScreen} with the screen on, ${current.eventsOffScreen} with it off",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (walk == null || walk?.endedAt != null) PrimaryButton("2. Start a walk", { LiveCounter.start(this@StepTestActivity); note("Walk started") }, Modifier.fillMaxWidth())
                else PrimaryButton("3. Stop the walk", { LiveCounter.stop(this@StepTestActivity); note("Walk stopped. Live: ${LiveCounter.walk.value?.steps}") }, Modifier.fillMaxWidth())
                SecondaryButton(
                    if (copied) "Copied" else "4. Copy the results",
                    {
                        // The end is what matters, and the clipboard has a size limit.
                        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Step test", log.takeIf { it.exists() }?.readText().orEmpty().takeLast(60_000)))
                        copied = true
                    },
                    Modifier.fillMaxWidth().padding(bottom = 16.dp)
                )
            }
        }
    }
}
