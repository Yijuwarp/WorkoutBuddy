package com.example.workoutbuddy.steps

import androidx.health.connect.client.HealthConnectFeatures
import kotlinx.coroutines.CancellationException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import androidx.activity.result.contract.ActivityResultContract
import androidx.annotation.RequiresApi
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.Period

// The library needs Android 8 and Health Connect itself Android 9. The app runs on Android 7, so
// nothing from the library may be touched before the version is checked.

private const val HEALTH_CONNECT_APP = "com.google.android.apps.healthdata"

/** Android's shared health store. Holds what the phone, watches and other apps counted, without duplicates. */
@RequiresApi(Build.VERSION_CODES.P)
class HealthConnectSteps(private val context: Context) : StepSource {

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    override suspend fun isAllowed(): Boolean = ReadSteps in client.permissionController.getGrantedPermissions()

    override suspend fun read(days: LongRange): Map<Long, Int> {
        val from = LocalDate.ofEpochDay(days.first).atStartOfDay()
        val to = LocalDate.ofEpochDay(days.last + 1).atStartOfDay()
        return client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(from, to), Period.ofDays(1))
        ).mapNotNull { bucket ->
            bucket.result[StepsRecord.COUNT_TOTAL]?.let { bucket.startTime.toLocalDate().toEpochDay() to it.toInt() }
        }.toMap()
    }

    override suspend fun readDuring(times: List<LongRange>): List<Int> = times.map { time ->
        val range = TimeRangeFilter.between(Instant.ofEpochMilli(time.first), Instant.ofEpochMilli(maxOf(time.last, time.first + 1)))
        client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), range))[StepsRecord.COUNT_TOTAL]?.toInt() ?: 0
    }

    companion object {
        val ReadSteps: String by lazy { HealthPermission.getReadPermission(StepsRecord::class) }

        /** Reading while the app is closed needs a permission of its own. Only the steps widget asks for it. */
        const val READ_IN_BACKGROUND = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

        /** Whether this phone has that permission and it wasn't given yet. Call only when [status] is ready. */
        suspend fun canAskForBackground(context: Context): Boolean = try {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            ReadSteps in granted && READ_IN_BACKGROUND !in granted &&
                client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

        fun status(context: Context): HealthConnectStatus {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return HealthConnectStatus.UNAVAILABLE
            return when (HealthConnectClient.getSdkStatus(context)) {
                HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.READY
                // The library says the same for an old version as for none at all.
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                    if (isInstalled(context)) HealthConnectStatus.OUTDATED else HealthConnectStatus.NOT_INSTALLED
                else -> HealthConnectStatus.UNAVAILABLE
            }
        }

        private fun isInstalled(context: Context) =
            try { context.packageManager.getPackageInfo(HEALTH_CONNECT_APP, 0); true } catch (_: Exception) { false }

        /** Newer versions of Android 14 and later count the phone's steps into Health Connect. */
        fun countsPhoneSteps(): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 20

        /** Opens Health Connect itself. Only system apps may open the page for a single app. */
        fun settingsIntent(): Intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)

        /** Opens its Play Store page, to install or update it. */
        fun storeIntent(): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$HEALTH_CONNECT_APP&url=healthconnect%3A%2F%2Fonboarding"))
                .setPackage("com.android.vending")
    }
}

/** Asks Health Connect for a permission. The library is only touched once this is launched, which needs Health Connect to be there. */
abstract class AskHealthPermission(private val permission: () -> String) : ActivityResultContract<Unit, Boolean>() {
    private val contract by lazy { PermissionController.createRequestPermissionResultContract() }

    override fun createIntent(context: Context, input: Unit): Intent = contract.createIntent(context, setOf(permission()))

    override fun parseResult(resultCode: Int, intent: Intent?): Boolean = permission() in contract.parseResult(resultCode, intent)
}

class AskHealthConnect : AskHealthPermission({ HealthConnectSteps.ReadSteps })

class AskBackgroundSteps : AskHealthPermission({ HealthConnectSteps.READ_IN_BACKGROUND })
